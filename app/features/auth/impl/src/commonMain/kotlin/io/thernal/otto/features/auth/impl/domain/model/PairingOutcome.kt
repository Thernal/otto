package io.thernal.otto.features.auth.impl.domain.model

/**
 * How a claim ended: [Expired] — the code was gone or already used; [Unanswered] — no decision in time. [Paired] says
 * whether the Mac's keys were pinned: only when the QR's key id matched them.
 */
sealed interface PairingOutcome {
    data class Paired(
        val isKeyPinned: Boolean,
    ) : PairingOutcome

    data class Rejected(
        val reason: String?,
    ) : PairingOutcome

    data object Expired : PairingOutcome

    data object Unanswered : PairingOutcome
}
