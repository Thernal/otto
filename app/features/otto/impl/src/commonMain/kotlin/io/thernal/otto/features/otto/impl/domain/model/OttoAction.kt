package io.thernal.otto.features.otto.impl.domain.model

/**
 * A card Otto put up for the owner to run on a Mac. [digest] is the one the Mac wrote; [computedDigest] the phone's own,
 * from [run] and [inputs] as kept here — the two differ when what is shown is not what the Mac would run. [kid] and
 * [signature] are the Mac's, absent from a card it could not sign; [trust] is how they checked against the pin.
 */
data class OttoAction(
    val id: String,
    val macId: String,
    val mac: String,
    val taskId: String?,
    val title: String,
    val purpose: String,
    val run: OttoActionRun,
    val inputs: List<OttoActionInput>,
    val digest: String,
    val computedDigest: String,
    val state: OttoActionState,
    val result: OttoActionResult?,
    val createdAt: Long,
    val expiresAt: Long,
    val updatedAt: Long,
    val kid: String?,
    val signature: String?,
    val trust: OttoActionTrust,
)
