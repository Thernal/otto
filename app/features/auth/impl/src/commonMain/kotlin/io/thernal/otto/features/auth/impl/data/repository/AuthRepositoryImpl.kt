package io.thernal.otto.features.auth.impl.data.repository

import io.thernal.otto.features.auth.api.domain.model.MacPin
import io.thernal.otto.features.auth.impl.data.mapper.pairingNode
import io.thernal.otto.features.auth.impl.data.mapper.pairingProof
import io.thernal.otto.features.auth.impl.data.mapper.toMacPin
import io.thernal.otto.features.auth.impl.data.mapper.toMacPinDto
import io.thernal.otto.features.auth.impl.data.mapper.toPairingOutcome
import io.thernal.otto.features.auth.impl.data.model.DeviceRefreshRequestDto
import io.thernal.otto.features.auth.impl.data.model.PairingClaimRequestDto
import io.thernal.otto.features.auth.impl.data.source.AccessRuntimeDataSource
import io.thernal.otto.features.auth.impl.data.source.DeviceLocalDataSource
import io.thernal.otto.features.auth.impl.data.source.DeviceRemoteDataSource
import io.thernal.otto.features.auth.impl.data.source.PairingLocalDataSource
import io.thernal.otto.features.auth.impl.data.source.PairingRemoteDataSource
import io.thernal.otto.features.auth.impl.data.source.SessionRuntimeDataSource
import io.thernal.otto.features.auth.impl.domain.model.Access
import io.thernal.otto.features.auth.impl.domain.model.PairingOutcome
import io.thernal.otto.features.auth.impl.domain.repository.AuthRepository
import io.thernal.otto.core.firebase.database.api.data.DatabaseException
import io.thernal.otto.core.firebase.database.api.data.ServerValue
import io.thernal.otto.core.domain.failure.Failure
import io.thernal.otto.core.firebase.auth.api.data.SignInResult
import io.thernal.otto.core.firebase.auth.api.data.SocialSignIn
import io.thernal.otto.core.domain.safecall.safeCall
import io.thernal.otto.core.firebase.messaging.api.data.PushMessaging
import io.thernal.otto.core.protocol.DeviceNames
import io.thernal.otto.core.protocol.NameState
import io.thernal.otto.core.protocol.PairingDto
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.seconds

class AuthRepositoryImpl(
    private val socialSignIn: SocialSignIn,
    private val pushMessaging: PushMessaging,
    private val accessRuntimeDataSource: AccessRuntimeDataSource,
    private val sessionRuntimeDataSource: SessionRuntimeDataSource,
    private val deviceLocalDataSource: DeviceLocalDataSource,
    private val pairingLocalDataSource: PairingLocalDataSource,
    private val pairingRemoteDataSource: PairingRemoteDataSource,
    private val deviceRemoteDataSource: DeviceRemoteDataSource,
) : AuthRepository {
    override fun access(): StateFlow<Access> {
        return accessRuntimeDataSource.access()
    }

    override fun pairedDeviceId(): Flow<String?> {
        return combine(
            accessRuntimeDataSource.access(),
            pairingLocalDataSource.storedDeviceId(),
        ) { access, deviceId ->
            deviceId.takeIf { access == Access.Notify || access == Access.Paired }
        }.distinctUntilChanged()
    }

    override suspend fun sign(text: String): String {
        return deviceLocalDataSource.sign(data = text.encodeToByteArray())
    }

    override suspend fun signIn(): Boolean {
        return when (val result = socialSignIn.signInWithGoogle()) {
            is SignInResult.Success -> true
            SignInResult.Cancelled -> false
            is SignInResult.Failed -> throw Failure(message = result.message)
        }
    }

    override suspend fun defaultDeviceName(): String {
        return DeviceNames.default(taken = pairingRemoteDataSource.takenNames())
    }

    override suspend fun signOut() {
        socialSignIn.signOut()
    }

    override fun macPins(): Flow<Map<String, MacPin>> {
        return pairingLocalDataSource.macPins().map { pins -> pins.mapValues { (_, pin) -> pin.toMacPin() } }
    }

    override suspend fun pair(
        code: String,
        kid: String?,
        name: String,
        isNameChosen: Boolean,
    ): PairingOutcome {
        val userId = sessionRuntimeDataSource.userId().first() ?: throw Failure(message = "Not signed in")
        val deviceId = pairingLocalDataSource.deviceId(newId = pairingRemoteDataSource::newDeviceId)
        val publicKey = deviceLocalDataSource.publicKey()
        val claim = PairingClaimRequestDto(
            uid = userId,
            deviceId = deviceId,
            name = DeviceNames.valid(name) ?: throw Failure(message = "The device name is not valid"),
            named = if (isNameChosen) {
                NameState.Chosen
            } else {
                NameState.Default
            },
            model = deviceLocalDataSource.model,
            platform = deviceLocalDataSource.platform,
            fcmToken = pushMessaging.token(),
            publicKey = publicKey,
            claimedAt = ServerValue.Timestamp,
            proof = pairingProof(code = code, userId = userId, deviceId = deviceId, publicKey = publicKey),
        )
        val node = pairingNode(code = code)
        if (!claim(node = node, claim = claim)) {
            return PairingOutcome.Expired
        }
        val decision = decision(node = node) ?: return PairingOutcome.Unanswered
        val pairing = decision.pairing
        if (decision.outcome !is PairingOutcome.Paired || pairing == null) {
            return decision.outcome
        }
        pairingLocalDataSource.setPairedUserId(userId)
        // Only the keys whose id the Mac's own screen showed: none from a typed code, or from Firebase alone.
        val pin = kid?.let { shown -> pairing.keys?.toMacPinDto(macId = pairing.macId, qrKid = shown) }
            ?: return decision.outcome
        pairingLocalDataSource.setMacPin(macId = pairing.macId, pin = pin)
        return PairingOutcome.Paired(isKeyPinned = true)
    }

    override suspend fun answerNotify() {
        pairingLocalDataSource.setNotifyAnswered()
    }

    override suspend fun syncDevice() {
        pairedDeviceId().collectLatest { deviceId ->
            if (deviceId == null) {
                return@collectLatest
            }
            coroutineScope {
                val tokens = launch { refreshTokens(deviceId = deviceId) }
                awaitUnpaired(deviceId = deviceId)
                tokens.cancel()
            }
            forgetPairing()
        }
    }

    /**
     * The pairing here, then the sign-in: the rules know the owner alone, so a phone left signed in would go on
     * reading everything. Either write moves [access], which cancels this work, so both run to their end.
     */
    private suspend fun forgetPairing() {
        withContext(NonCancellable) {
            pairingLocalDataSource.clearPairedUserId()
            safeCall { socialSignIn.signOut() }
        }
    }

    /**
     * The current token at start — with `lastSeenAt`, so the Mac sees the phone was here — then every new one, and
     * again whenever the stored one differs: a computer empties a token FCM called dead.
     */
    private suspend fun refreshTokens(deviceId: String) {
        val stored = deviceRemoteDataSource.fcmToken(deviceId = deviceId)
            // Not read, not compared: the new tokens are still written.
            .onStart { emit(null) }
            .catch { }
        var written: String? = null
        combine(pushMessaging.tokens, stored) { token, onServer -> token to onServer }
            .collectLatest { (token, onServer) ->
                val isDifferent = onServer != null && onServer != token
                val isStale = token != written || isDifferent
                if (!isStale) {
                    return@collectLatest
                }
                // Refused once the Mac has removed the device, which awaitUnpaired sees too; reported, not retried.
                safeCall {
                    deviceRemoteDataSource.refresh(
                        deviceId = deviceId,
                        refresh = DeviceRefreshRequestDto(fcmToken = token, lastSeenAt = ServerValue.Timestamp),
                    )
                }.onSuccess { written = token }
            }
    }

    /** Returns once the device is gone, or its read is refused: another owner paired at the Mac since. */
    private suspend fun awaitUnpaired(deviceId: String) {
        deviceRemoteDataSource.exists(deviceId = deviceId)
            .retryWhen { error, _ ->
                val isRetried = error !is DatabaseException || !error.isPermissionDenied
                if (isRetried) {
                    delay(DeviceRetryDelay)
                }
                isRetried
            }
            .catch { emit(false) }
            .first { exists -> !exists }
    }

    /** `false` when the rules refuse it: the pairing is missing, expired or already claimed. */
    private suspend fun claim(
        node: String,
        claim: PairingClaimRequestDto,
    ): Boolean {
        try {
            // Offline, the database keeps the write until it is back; the user is told now instead.
            withTimeoutOrNull(ClaimTimeout) { pairingRemoteDataSource.claim(node = node, claim = claim) }
                ?: throw Failure(message = "The claim was not written within $ClaimTimeout")
        } catch (refused: DatabaseException) {
            if (refused.isPermissionDenied) {
                return false
            }
            throw Failure(message = refused.message, cause = refused)
        }
        return true
    }

    /** The daemon's decision and the pairing it is in — none when it is gone — or `null` when none came in time. */
    private suspend fun decision(node: String): Decision? {
        return withTimeoutOrNull(DecisionTimeout) {
            pairingRemoteDataSource.pairing(node = node)
                .catch { error ->
                    // A pairing the daemon deleted is no longer readable: it has expired.
                    if (error !is DatabaseException || !error.isPermissionDenied) {
                        throw error
                    }
                    emit(null)
                }
                .mapNotNull { pairing ->
                    pairing.toPairingOutcome()?.let { outcome -> Decision(pairing = pairing, outcome = outcome) }
                }
                .first()
        }
    }
}

private val ClaimTimeout = 15.seconds
private val DecisionTimeout = 30.seconds
private val DeviceRetryDelay = 30.seconds

private data class Decision(
    val pairing: PairingDto?,
    val outcome: PairingOutcome,
)
