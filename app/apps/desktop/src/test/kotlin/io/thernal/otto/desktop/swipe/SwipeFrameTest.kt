package io.thernal.otto.desktop.swipe

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import io.thernal.otto.core.designsystem.foundation.ot.OtDevice
import io.thernal.otto.core.designsystem.foundation.ot.OtThemeProvider
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers

/** The page drawn tells the trackpad where it is, and goes where the fingers say. */
class SwipeFrameTest {
    private val swipe = PageSwipe()
    private val gone = mutableListOf<Boolean>()
    private var now = 0L
    private val scene = ImageComposeScene(width = 600, height = 400, density = Density(2f), coroutineContext = Dispatchers.Unconfined) {
        OtThemeProvider(isDark = true, device = OtDevice.Desk) {
            SwipeFrame(swipe = swipe, canGoBack = true, canGoForward = false, onGo = { gone += it }, modifier = Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxSize())
            }
        }
    }

    @AfterTest
    fun close() = scene.close()

    @Test
    fun `a swipe over the page goes back once`() {
        draw()
        assertFalse(hear(0f, ScrollPhase.Began))
        assertTrue(hear(130f, ScrollPhase.Moved))
        assertTrue(hear(0f, ScrollPhase.Ended))
        draw()
        assertEquals(listOf(true), gone)
    }

    @Test
    fun `forward is not the page's when there is nothing ahead`() {
        draw()
        hear(0f, ScrollPhase.Began)
        assertFalse(hear(-130f, ScrollPhase.Moved))
        hear(0f, ScrollPhase.Ended)
        draw()
        assertEquals(emptyList(), gone)
    }

    private fun hear(
        dx: Float,
        phase: ScrollPhase,
    ): Boolean = swipe.hear(step = ScrollStep(dx = dx, dy = 0f, phase = phase), x = 290f, fromBottom = 10f)

    private fun draw() = repeat(FRAMES) {
        now += FRAME_NANOS
        scene.render(now)
        Thread.sleep(FRAME_MS)
    }

    private companion object {
        const val FRAMES = 12
        const val FRAME_NANOS = 16_000_000L
        const val FRAME_MS = 16L
    }
}
