package io.thernal.otto.desktop.swipe

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Which of the window's scrolls are the page's. */
class PageSwipeTest {
    private val swipe = PageSwipe().apply {
        reach = SwipeReach(left = 200f, top = 0f, right = 900f, bottom = 700f, windowHeight = 700f, canGoBack = true)
    }

    private fun hear(
        dx: Float,
        phase: ScrollPhase,
        x: Float,
    ): Boolean = swipe.hear(step = ScrollStep(dx = dx, dy = 0f, phase = phase), x = x, fromBottom = 300f)

    @Test
    fun `a swipe over the column beside the page is not the page's`() {
        assertFalse(hear(0f, ScrollPhase.Began, x = 100f))
        assertFalse(hear(80f, ScrollPhase.Moved, x = 400f))
    }

    @Test
    fun `one begun over the page stays its own past its edge`() {
        assertFalse(hear(0f, ScrollPhase.Began, x = 400f))
        assertTrue(hear(80f, ScrollPhase.Moved, x = 400f))
        assertTrue(hear(80f, ScrollPhase.Moved, x = 100f))
        assertTrue(hear(0f, ScrollPhase.Ended, x = 100f))
    }
}
