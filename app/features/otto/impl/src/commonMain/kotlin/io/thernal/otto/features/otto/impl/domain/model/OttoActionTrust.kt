package io.thernal.otto.features.otto.impl.domain.model

/**
 * Whether the phone can vouch that a card is its Mac's: the card is checked against the keys pinned when the phone
 * paired at that Mac, never against what `/macs` says. Only a [Verified] card asks the owner for anything.
 */
enum class OttoActionTrust {
    /** Signed with the pinned keys, and the signature verifies. */
    Verified,

    /** No keys pinned for its Mac: the phone has not paired there since the Mac has keys. */
    NoPin,

    /** Signed with keys that are not the pinned ones: the Mac's keys changed, or the card is not that Mac's. */
    OtherKey,

    /** Not signed: the Mac had no keys it could read. */
    Unsigned,

    /** Names the pinned keys, but its signature does not verify: the card did not come from that Mac. */
    Forged,
}
