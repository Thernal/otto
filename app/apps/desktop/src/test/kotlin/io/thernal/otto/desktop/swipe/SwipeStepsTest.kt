package io.thernal.otto.desktop.swipe

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/** Two fingers over the page: whose the swipe is, and where it goes. */
class SwipeStepsTest {
    private var ticks = 0
    private val steps = SwipeSteps(canGo = { isBack -> isBack }, onTick = { ticks++ })

    private fun hear(
        dx: Float,
        dy: Float = 0f,
        phase: ScrollPhase = ScrollPhase.Moved,
    ): SwipeMove = steps.hear(ScrollStep(dx = dx, dy = dy, phase = phase))

    private fun begin() = hear(0f, phase = ScrollPhase.Began)

    private fun end() = hear(0f, phase = ScrollPhase.Ended)

    @Test
    fun `right past the point goes back, with one tick there`() {
        begin()
        assertEquals(SwipeMove.Pass, hear(4f, 0.5f))
        assertEquals(SwipeMove.Pull(64f), hear(60f))
        assertEquals(0, ticks)
        hear(60f)
        hear(40f)
        assertEquals(1, ticks)
        assertEquals(SwipeMove.Go(isBack = true, travel = 164f), end())
        assertEquals(1, ticks)
    }

    @Test
    fun `short of the point the page springs back`() {
        begin()
        hear(30f)
        hear(2f)
        assertEquals(SwipeMove.Return(32f), end())
        assertEquals(0, ticks)
    }

    @Test
    fun `a flick from half the way goes, and ticks`() {
        begin()
        hear(50f)
        hear(25f)
        assertIs<SwipeMove.Go>(end())
        assertEquals(1, ticks)
    }

    @Test
    fun `down is a scroll to its end, however it turns`() {
        begin()
        assertEquals(SwipeMove.Pass, hear(1f, 8f))
        assertEquals(SwipeMove.Pass, hear(90f))
        assertEquals(SwipeMove.Pass, end())
    }

    @Test
    fun `with nowhere to go the swipe is not the page's`() {
        begin()
        assertEquals(SwipeMove.Pass, hear(-60f))
        assertEquals(SwipeMove.Pass, hear(200f))
        assertEquals(SwipeMove.Pass, end())
    }

    @Test
    fun `what the system cancels never goes`() {
        begin()
        hear(200f)
        assertEquals(SwipeMove.Return(200f), hear(0f, phase = ScrollPhase.Cancelled))
    }

    @Test
    fun `what runs on after a pull is the page's, after a scroll it is not`() {
        begin()
        hear(200f)
        end()
        assertEquals(SwipeMove.Hold, hear(30f, phase = ScrollPhase.Momentum))
        begin()
        hear(0f, 20f)
        end()
        assertEquals(SwipeMove.Pass, hear(0f, 30f, ScrollPhase.Momentum))
    }

    @Test
    fun `a wheel is never a swipe`() {
        assertEquals(SwipeMove.Pass, hear(200f, phase = ScrollPhase.Wheel))
        assertEquals(SwipeMove.Pass, hear(200f))
    }
}
