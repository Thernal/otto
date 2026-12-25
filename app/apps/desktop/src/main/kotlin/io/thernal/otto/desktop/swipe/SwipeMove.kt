package io.thernal.otto.desktop.swipe

/** What a step of the fingers does to the page. */
sealed interface SwipeMove {
    /** The step is not the page's: what is under the fingers has it. */
    data object Pass : SwipeMove

    /** The step is the page's, and moves nothing. */
    data object Hold : SwipeMove

    /** The page is pulled [travel] points, to the right positive: the way back. */
    data class Pull(val travel: Float) : SwipeMove

    /** Let go too early: the page springs back from [travel]. */
    data class Return(val travel: Float) : SwipeMove

    /** Let go far enough: back, or forward. */
    data class Go(val isBack: Boolean, val travel: Float) : SwipeMove
}
