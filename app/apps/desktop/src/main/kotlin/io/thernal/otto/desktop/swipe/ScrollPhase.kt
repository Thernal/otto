package io.thernal.otto.desktop.swipe

enum class ScrollPhase {
    Began,
    Moved,
    Ended,
    Cancelled,

    /** What goes on by itself once the fingers are up. */
    Momentum,

    /** A wheel with notches: no fingers. */
    Wheel,
}
