package io.thernal.otto.features.auth.impl.data.repository

import io.thernal.otto.features.auth.impl.data.mapper.pairingProof
import io.thernal.otto.features.auth.impl.data.source.AccessRuntimeDataSource
import io.thernal.otto.features.auth.impl.data.source.DeviceLocalDataSource
import io.thernal.otto.features.auth.impl.data.source.DeviceRemoteDataSourceImpl
import io.thernal.otto.features.auth.impl.data.source.PairingLocalDataSource
import io.thernal.otto.features.auth.impl.data.source.PairingRemoteDataSourceImpl
import io.thernal.otto.features.auth.impl.data.source.SessionRuntimeDataSource
import io.thernal.otto.features.auth.api.domain.model.MacPin
import io.thernal.otto.features.auth.impl.data.model.MacPinDto
import io.thernal.otto.features.auth.impl.domain.model.Access
import io.thernal.otto.features.auth.impl.domain.model.PairingOutcome
import dev.mokkery.answering.returns
import dev.mokkery.every
import dev.mokkery.everySuspend
import dev.mokkery.mock
import io.thernal.otto.core.protocol.Platform
import io.thernal.otto.core.firebase.database.testing.FakeRealtimeDatabase
import io.thernal.otto.core.firebase.testing.FakePushMessaging
import io.thernal.otto.core.firebase.testing.FakeSocialSignIn
import io.thernal.otto.core.storage.testing.FakeKeyValueStore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

@OptIn(ExperimentalCoroutinesApi::class)
class AuthRepositoryImplTest {
    private val realtimeDatabase = FakeRealtimeDatabase(now = { NOW })
    private val pushMessaging = FakePushMessaging(initialToken = "token-1")
    private val keyValueStore = FakeKeyValueStore()
    private val socialSignIn = FakeSocialSignIn()
    private val pairingLocalDataSource = PairingLocalDataSource(keyValueStore = keyValueStore)

    @Test
    fun `a paired phone sends its push token and when it was seen`() = runTest {
        pairPhone()
        val authRepository = repository()

        backgroundScope.launch { authRepository.syncDevice() }
        runCurrent()

        assertEquals(JsonPrimitive("token-1"), realtimeDatabase.get("devices/$DEVICE_ID/fcmToken"))
        assertEquals(JsonPrimitive(NOW), realtimeDatabase.get("devices/$DEVICE_ID/lastSeenAt"))
    }

    @Test
    fun `a new push token replaces the old one`() = runTest {
        pairPhone()
        val authRepository = repository()
        backgroundScope.launch { authRepository.syncDevice() }
        runCurrent()

        pushMessaging.newToken("token-2")
        runCurrent()

        assertEquals(JsonPrimitive("token-2"), realtimeDatabase.get("devices/$DEVICE_ID/fcmToken"))
    }

    @Test
    fun `a token a computer emptied is written again`() = runTest {
        pairPhone()
        val authRepository = repository()
        backgroundScope.launch { authRepository.syncDevice() }
        runCurrent()

        realtimeDatabase.set("devices/$DEVICE_ID/fcmToken", JsonPrimitive(""))
        runCurrent()

        assertEquals(JsonPrimitive("token-1"), realtimeDatabase.get("devices/$DEVICE_ID/fcmToken"))
    }

    @Test
    fun `the phone forgets a pairing the Mac removed`() = runTest {
        pairPhone()
        val authRepository = repository()
        backgroundScope.launch { authRepository.syncDevice() }
        runCurrent()

        realtimeDatabase.remove("devices/$DEVICE_ID")
        runCurrent()

        assertEquals(Access.Unpaired, authRepository.access().value)
        assertEquals(1, socialSignIn.signOuts)
    }

    @Test
    fun `the phone forgets a pairing another owner took over`() = runTest {
        pairPhone()
        val authRepository = repository()
        realtimeDatabase.deny("devices")

        backgroundScope.launch { authRepository.syncDevice() }
        runCurrent()

        assertEquals(Access.Unpaired, authRepository.access().value)
        assertEquals(1, socialSignIn.signOuts)
    }

    @Test
    fun `an unpaired phone writes nothing`() = runTest {
        val authRepository = repository()
        realtimeDatabase.set("devices/$DEVICE_ID", storedDevice())
        pairingLocalDataSource.deviceId { DEVICE_ID }

        backgroundScope.launch { authRepository.syncDevice() }
        runCurrent()

        assertEquals(JsonPrimitive("token-0"), realtimeDatabase.get("devices/$DEVICE_ID/fcmToken"))
    }

    @Test
    fun `pairing with the QR's key id pins the Mac's keys`() = runTest {
        realtimeDatabase.set("pairing/$NODE", decidedPairing())
        val authRepository = repository()

        val outcome = authRepository.pair(code = CODE, kid = KID, name = NAME, isNameChosen = false)

        assertEquals(PairingOutcome.Paired(isKeyPinned = true), outcome)
        assertEquals(mapOf(MAC_ID to MacPin(kid = KID, seal = SEAL, sign = SIGN)), authRepository.macPins().first())
    }

    @Test
    fun `pairing with another key id or with a typed code pins nothing`() = runTest {
        realtimeDatabase.set("pairing/$NODE", decidedPairing())
        val authRepository = repository()

        assertEquals(
            PairingOutcome.Paired(isKeyPinned = false),
            authRepository.pair(code = CODE, kid = OTHER_KID, name = NAME, isNameChosen = false),
        )
        assertEquals(
            PairingOutcome.Paired(isKeyPinned = false),
            authRepository.pair(code = CODE, kid = null, name = NAME, isNameChosen = false),
        )
        assertEquals(emptyMap(), authRepository.macPins().first())
    }

    @Test
    fun `pairing again at a Mac replaces its pin`() = runTest {
        pairingLocalDataSource.setMacPin(
            macId = MAC_ID,
            pin = MacPinDto(kid = OTHER_KID, seal = SIGN, sign = SEAL),
        )
        realtimeDatabase.set("pairing/$NODE", decidedPairing())
        val authRepository = repository()

        authRepository.pair(code = CODE, kid = KID, name = NAME, isNameChosen = false)

        assertEquals(KID, authRepository.macPins().first().getValue(MAC_ID).kid)
    }

    @Test
    fun `the claim carries the phone's name and its model and whether it was chosen`() = runTest {
        realtimeDatabase.set("pairing/$NODE", decidedPairing())

        repository().pair(code = CODE, kid = KID, name = "Kitchen phone", isNameChosen = true)

        val claim = realtimeDatabase.get("pairing/$NODE/claim") as JsonObject
        assertEquals(JsonPrimitive("Kitchen phone"), claim["name"])
        assertEquals(JsonPrimitive("chosen"), claim["named"])
        assertEquals(JsonPrimitive("Pixel 9"), claim["model"])
        val proof = pairingProof(
            code = CODE,
            userId = (claim.getValue("uid") as JsonPrimitive).content,
            deviceId = (claim.getValue("deviceId") as JsonPrimitive).content,
            publicKey = (claim.getValue("publicKey") as JsonPrimitive).content,
        )
        assertEquals(JsonPrimitive(proof), claim["proof"])
    }

    @Test
    fun `a default name avoids the names of the owner's computers and phones`() = runTest {
        realtimeDatabase.set("macs/m1/name", JsonPrimitive("Quiet Heron"))
        realtimeDatabase.set("devices/d1/name", JsonPrimitive("Amber Otter"))

        val name = repository().defaultDeviceName()

        assertNotEquals("Quiet Heron", name)
        assertNotEquals("Amber Otter", name)
        assertEquals(2, name.split(" ").size)
    }

    private suspend fun pairPhone() {
        realtimeDatabase.set("devices/$DEVICE_ID", storedDevice())
        pairingLocalDataSource.deviceId { DEVICE_ID }
        pairingLocalDataSource.setPairedUserId(USER_ID)
        pairingLocalDataSource.setNotifyAnswered()
    }

    private fun TestScope.repository(): AuthRepositoryImpl {
        val sessionRuntimeDataSource = object : SessionRuntimeDataSource {
            override fun userId(): Flow<String?> {
                return MutableStateFlow(USER_ID)
            }
        }
        return AuthRepositoryImpl(
            socialSignIn = socialSignIn,
            pushMessaging = pushMessaging,
            accessRuntimeDataSource = AccessRuntimeDataSource(
                sessionRuntimeDataSource = sessionRuntimeDataSource,
                pairingLocalDataSource = pairingLocalDataSource,
                dispatcher = UnconfinedTestDispatcher(testScheduler),
            ),
            sessionRuntimeDataSource = sessionRuntimeDataSource,
            deviceLocalDataSource = mock<DeviceLocalDataSource> {
                every { model } returns "Pixel 9"
                every { platform } returns Platform.Android
                everySuspend { publicKey() } returns "key"
            },
            pairingLocalDataSource = pairingLocalDataSource,
            pairingRemoteDataSource = PairingRemoteDataSourceImpl(realtimeDatabase = realtimeDatabase),
            deviceRemoteDataSource = DeviceRemoteDataSourceImpl(realtimeDatabase = realtimeDatabase),
        )
    }

    /** The protocol's `pairing/paired.json` keys: the Mac decided before the claim arrives, as a fast daemon would. */
    private fun decidedPairing(): JsonObject {
        return buildJsonObject {
            put("macId", MAC_ID)
            put("createdAt", NOW)
            put("expiresAt", NOW + PAIRING_LIFE)
            put(
                "keys",
                buildJsonObject {
                    put("kid", KID)
                    put("seal", SEAL)
                    put("sign", SIGN)
                },
            )
            put("state", "paired")
        }
    }

    private fun storedDevice(): JsonObject {
        return buildJsonObject {
            put("name", "Pixel 9")
            put("platform", "android")
            put("fcmToken", "token-0")
            put("publicKey", "key")
            put("pairedAt", 1L)
            put("lastSeenAt", 1L)
        }
    }
}

private const val DEVICE_ID = "-device"
private const val USER_ID = "owner"
private const val NOW = 1_700_000_000_000L
private const val CODE = "k3Jd8sQ1vX0mB7pLw2ZtYg"

/** Where the database keeps the pairing of [CODE]: never under the code itself. */
private const val NODE = "9O0SGDOFltugERuVsCkRcQ"
private const val MAC_ID = "q7ZpX2mN4vB8kT1w"
private const val KID = "UHT9krFuwzMbIf4SSs3gnQ"
private const val OTHER_KID = "AAAAAAAAAAAAAAAAAAAAAA"
private const val SEAL = "BOhJEnzxqgnhuGkwzJhLue_fh_7cHvgRT3L0lKqh7Ftaqvtr2IdfY1LzTwtpm2J5uH-bPKHOOmejjHFbZZp8gHY"
private const val SIGN = "BF-BupuaxqVEM6KCH-c9o1ifhEafc8Aajzt6yfeWlqwKrgdoJp26RJIAUCcTaDRDN_B38woGsB-J6eXfxelxF_8"
private const val PAIRING_LIFE = 300_000L

private const val NAME = "Amber Otter"
