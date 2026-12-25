package io.thernal.otto.desktop.swipe

/** One step of a trackpad's scroll as the system tells it: how far, in points, right and down positive, and its [phase]. */
data class ScrollStep(
    val dx: Float,
    val dy: Float,
    val phase: ScrollPhase,
)
