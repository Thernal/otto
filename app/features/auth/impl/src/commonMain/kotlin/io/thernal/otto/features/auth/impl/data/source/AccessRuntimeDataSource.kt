package io.thernal.otto.features.auth.impl.data.source

import io.thernal.otto.features.auth.impl.domain.model.Access
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/**
 * Where the user stands, for the app's whole run: guards read it synchronously. Paired means paired for the
 * user signed in now — another account on this phone pairs again; the notifications step is asked once per
 * phone, not per pairing.
 */
class AccessRuntimeDataSource(
    sessionRuntimeDataSource: SessionRuntimeDataSource,
    pairingLocalDataSource: PairingLocalDataSource,
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)

    private val access: StateFlow<Access> = combine(
        sessionRuntimeDataSource.userId(),
        pairingLocalDataSource.pairedUserId(),
        pairingLocalDataSource.isNotifyAnswered(),
    ) { userId, pairedUserId, isNotifyAnswered ->
        when {
            userId == null -> Access.SignedOut
            userId != pairedUserId -> Access.Unpaired
            isNotifyAnswered -> Access.Paired
            else -> Access.Notify
        }
    }.stateIn(scope = scope, started = SharingStarted.Eagerly, initialValue = Access.Unknown)

    fun access(): StateFlow<Access> {
        return access
    }
}
