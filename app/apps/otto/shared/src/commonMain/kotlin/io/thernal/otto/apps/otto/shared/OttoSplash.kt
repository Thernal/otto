package io.thernal.otto.apps.otto.shared

/** How the app opens. */
enum class OttoSplash {
    /** Straight to its first screen: back from the background, or opened from a notification. */
    None,

    Moving,

    /** The phone asks for less motion: the whole picture, for a moment. */
    Still,
}
