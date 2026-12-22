package io.thernal.otto.features.otto.impl.domain.model

/** Why a card cannot be run. */
enum class OttoActionBlock {
    /** Not open any more: running, over, or declined. */
    Closed,
    Expired,

    /** The phone cannot vouch that the card is its Mac's: its trust is not verified. */
    Unverified,

    /** The phone's digest of what is shown is not the Mac's: the card is not what the Mac would run. */
    DigestMismatch,
    InvalidInput,

    /** The phone has no secure lock screen. */
    NoScreenLock,
}
