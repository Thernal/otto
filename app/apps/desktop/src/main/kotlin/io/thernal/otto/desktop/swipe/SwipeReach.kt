package io.thernal.otto.desktop.swipe

/** Where a swipe is the page's and where it may go: the page's edges in the window, in points from its content's top left. */
data class SwipeReach(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 0f,
    val bottom: Float = 0f,
    val windowHeight: Float = 0f,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
) {
    /** Whether the page is under a point the system counts from the window's bottom left. */
    fun isUnder(
        x: Float,
        fromBottom: Float,
    ): Boolean {
        val y = windowHeight - fromBottom
        return x in left..right && y in top..bottom
    }
}
