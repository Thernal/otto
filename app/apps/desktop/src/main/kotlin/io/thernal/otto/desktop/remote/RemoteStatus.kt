package io.thernal.otto.desktop.remote

/** Where the desktop stands when no daemon runs on its computer. */
sealed interface RemoteStatus {
    /** Remote mode is not set up here: [reason] says what is missing. */
    data class Off(val reason: String) : RemoteStatus

    /** Nobody is signed in: the owner presses Sign in with Google. */
    data object SignedOut : RemoteStatus

    /** The browser is open on Google's page. */
    data object SigningIn : RemoteStatus

    /** Signed in, not yet added from a phone: [link] is the QR's text, valid until [expiresAt] (millis). */
    data class NeedsAdding(val link: String, val expiresAt: Long) : RemoteStatus

    /** Signed in and added: the board reads the database. */
    data object Active : RemoteStatus

    /** Something failed, in [reason]'s words; it is tried again. */
    data class Failed(val reason: String) : RemoteStatus
}
