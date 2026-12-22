package io.thernal.otto.features.settings.impl.domain.model

/** What a scanned `otto://add?…` text turned out to be. */
sealed interface DesktopLinkReading {
    data class Valid(
        val link: DesktopLink,
    ) : DesktopLinkReading

    /** Not an add link, or one with a field the protocol would refuse. */
    data object Malformed : DesktopLinkReading

    /** A well-formed link whose `exp` has passed: the desktop shows a fresh QR. */
    data object Stale : DesktopLinkReading
}
