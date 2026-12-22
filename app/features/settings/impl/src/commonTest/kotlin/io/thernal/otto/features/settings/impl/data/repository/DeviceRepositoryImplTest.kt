package io.thernal.otto.features.settings.impl.data.repository

import dev.mokkery.answering.returns
import dev.mokkery.every
import dev.mokkery.everySuspend
import dev.mokkery.matcher.any
import dev.mokkery.mock
import dev.mokkery.verify.VerifyMode
import dev.mokkery.verifySuspend
import io.thernal.otto.core.domain.failure.Failure
import io.thernal.otto.core.firebase.database.testing.FakeRealtimeDatabase
import io.thernal.otto.features.auth.api.domain.model.MacPin
import io.thernal.otto.features.auth.api.domain.repository.AuthSharedRepository
import io.thernal.otto.features.commands.api.domain.model.CommandName
import io.thernal.otto.features.commands.api.domain.model.CommandOutcome
import io.thernal.otto.features.commands.api.domain.repository.CommandSharedRepository
import io.thernal.otto.features.otto.api.domain.model.OttoSharedLocal
import io.thernal.otto.features.otto.api.domain.repository.OttoSharedRepository
import io.thernal.otto.features.settings.impl.data.source.DeviceRemoteDataSourceImpl
import io.thernal.otto.features.settings.impl.domain.model.DesktopLink
import io.thernal.otto.features.settings.impl.domain.model.DeviceKind
import io.thernal.otto.features.settings.impl.domain.model.DevicePlatform
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant

class DeviceRepositoryImplTest {
    private val realtimeDatabase = FakeRealtimeDatabase(now = { NOW })
    private val commands = mock<CommandSharedRepository> {
        everySuspend { run(any(), any(), any()) } returns CommandOutcome.Done(output = null)
    }

    @Test
    fun `computers come first and then phones with this phone and Otto's computer marked`() = runTest {
        seed()

        val devices = repository().devices().first()

        assertEquals(listOf("Loft", "Quiet Heron", "Kitchen phone", "Pixel"), devices.map { it.name })
        assertTrue(devices.single { it.id == "mac-b" }.isOttoHere)
        assertEquals(OttoSharedLocal.Working, devices.single { it.id == "mac-a" }.localOtto)
        assertEquals(null, devices.single { it.id == "mac-b" }.localOtto)
        assertTrue(devices.single { it.id == "phone-1" }.isThisPhone)
        assertEquals(DevicePlatform.Linux, devices.single { it.id == "mac-b" }.platform)
        assertEquals("build-box-01", devices.single { it.id == "mac-b" }.detail)
        assertEquals("Pixel 9", devices.single { it.id == "phone-1" }.detail)
    }

    @Test
    fun `a computer is renamed by the signed command sent to it`() = runTest {
        seed()
        val repository = repository()
        val computer = repository.devices().first().single { it.id == "mac-a" }

        repository.rename(device = computer, name = "Workshop")

        verifySuspend { commands.run("mac-a", CommandName.DeviceRename, mapOf("name" to "Workshop")) }
    }

    @Test
    fun `a phone is renamed by the owner's write under devices and is then chosen`() = runTest {
        seed()
        val repository = repository()
        val phone = repository.devices().first().single { it.id == "phone-2" }

        repository.rename(device = phone, name = "Desk phone")

        assertEquals(JsonPrimitive("Desk phone"), realtimeDatabase.get("devices/phone-2/name"))
        assertEquals(JsonPrimitive("chosen"), realtimeDatabase.get("devices/phone-2/named"))
        verifySuspend(VerifyMode.not) { commands.run(any(), any(), any()) }
    }

    @Test
    fun `a phone is removed by deviceUnpair sent to the computer heard from last`() = runTest {
        seed()
        val repository = repository()
        val phone = repository.devices().first().single { it.id == "phone-2" }

        repository.remove(phone)

        verifySuspend { commands.run("mac-b", CommandName.DeviceUnpair, mapOf("deviceId" to "phone-2")) }
    }

    @Test
    fun `a computer is forgotten through another computer that is online`() = runTest {
        seed()
        val repository = repository()
        val computer = repository.devices().first().single { it.id == "mac-a" }

        repository.remove(computer)

        verifySuspend { commands.run("mac-b", CommandName.DeviceForget, mapOf("macId" to "mac-a")) }
    }

    @Test
    fun `with no other computer online nothing is sent and it fails`() = runTest {
        seed(macBSeen = NOW - 3_600_000)
        val repository = repository()
        val computer = repository.devices().first().single { it.id == "mac-a" }

        assertFailsWith<Failure> { repository.remove(computer) }
        verifySuspend(VerifyMode.not) { commands.run(any(), any(), any()) }
    }

    @Test
    fun `a computer that refuses makes the rename fail`() = runTest {
        seed()
        everySuspend { commands.run(any(), any(), any()) } returns CommandOutcome.Failed(error = "refused")
        val repository = repository()
        val computer = repository.devices().first().single { it.id == "mac-a" }

        assertFailsWith<Failure> { repository.rename(device = computer, name = "Workshop") }
        assertEquals(DeviceKind.Computer, computer.kind)
    }

    @Test
    fun `a desktop is added by the signed command sent to the computer heard from most recently`() = runTest {
        seed()

        repository().addDesktop(DesktopLink(deviceId = "desk-1", publicKey = "KEY", name = "Studio"))

        verifySuspend {
            commands.run(
                "mac-b",
                CommandName.DeviceAdd,
                mapOf("deviceId" to "desk-1", "publicKey" to "KEY", "name" to "Studio", "platform" to "desktop"),
            )
        }
    }

    @Test
    fun `a desktop is added at every computer online`() = runTest {
        seed(macASeen = NOW - 120_000)

        repository().addDesktop(DesktopLink(deviceId = "desk-1", publicKey = "KEY", name = "Studio"))

        verifySuspend { commands.run("mac-b", CommandName.DeviceAdd, any()) }
        verifySuspend { commands.run("mac-a", CommandName.DeviceAdd, any()) }
    }

    @Test
    fun `with no computer online a desktop is not added`() = runTest {
        seed(macBSeen = NOW - 3_600_000, macASeen = NOW - 3_600_000)

        assertFailsWith<Failure> {
            repository().addDesktop(DesktopLink(deviceId = "desk-1", publicKey = "KEY", name = "Studio"))
        }
        verifySuspend(VerifyMode.not) { commands.run(any(), any(), any()) }
    }

    private suspend fun seed(
        macBSeen: Long = NOW - 60_000,
        macASeen: Long = NOW - 7_200_000,
    ) {
        realtimeDatabase.set("macs/mac-a", mac(name = "Loft", seen = macASeen, platform = "macos"))
        realtimeDatabase.set(
            "macs/mac-b",
            mac(name = "Quiet Heron", seen = macBSeen, platform = "linux", host = "build-box-01"),
        )
        realtimeDatabase.set("devices/phone-1", phone(name = "Kitchen phone", model = "Pixel 9"))
        realtimeDatabase.set("devices/phone-2", phone(name = "Pixel", model = null))
    }

    private fun mac(
        name: String,
        seen: Long,
        platform: String,
        host: String? = null,
    ): JsonObject {
        return buildJsonObject {
            put("name", name)
            put("named", "chosen")
            put("platform", platform)
            host?.let { put("host", it) }
            put("aliases", buildJsonObject { put("ci", "alias:ci") })
            put("startedAt", seen)
            put("lastSeenAt", seen)
        }
    }

    private fun phone(
        name: String,
        model: String?,
    ): JsonObject {
        return buildJsonObject {
            put("name", name)
            put("named", "chosen")
            model?.let { put("model", it) }
            put("platform", "android")
            put("fcmToken", "t")
            put("publicKey", "k")
            put("pairedAt", NOW)
            put("lastSeenAt", NOW)
        }
    }

    private fun repository(): DeviceRepositoryImpl {
        return DeviceRepositoryImpl(
            deviceRemoteDataSource = DeviceRemoteDataSourceImpl(realtimeDatabase = realtimeDatabase),
            commandSharedRepository = commands,
            authSharedRepository = object : AuthSharedRepository {
                override suspend fun signOut() {}

                override fun pairedDeviceId(): Flow<String?> = flowOf("phone-1")

                override suspend fun sign(text: String): String = "sig"

                override fun macPins(): Flow<Map<String, MacPin>> = flowOf(emptyMap())
            },
            ottoSharedRepository = mock<OttoSharedRepository> {
                every { assistantMacIds() } returns flowOf(setOf("mac-b"))
                every { localOttos() } returns flowOf(mapOf("mac-a" to OttoSharedLocal.Working))
            },
            clock = object : Clock {
                override fun now(): Instant = Instant.fromEpochMilliseconds(NOW)
            },
        )
    }
}

private const val NOW = 1_793_000_000_000L
