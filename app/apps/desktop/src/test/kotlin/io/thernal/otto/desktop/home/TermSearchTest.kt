package io.thernal.otto.desktop.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.Dispatchers

/** An agent's terminal that is not known yet when its tab opens. */
class TermSearchTest {
    private val panes = mutableMapOf<String, TermSpec>()
    private var agent by mutableStateOf("new")
    private var shown: TermSpec? = null
    private var nanos = 0L

    @Test
    fun `a pane written after the tab opened is found while the tab stays open`() = withScene { scene ->
        scene.frames()
        assertNull(shown)
        panes["new"] = pane("%354")
        scene.frames()
        assertEquals(pane("%354"), shown)
    }

    @Test
    fun `another tab shows its own pane at once, never the last one's`() = withScene { scene ->
        panes["new"] = pane("%354")
        panes["other"] = pane("%9")
        scene.frames()
        agent = "other"
        scene.frame()
        assertEquals(pane("%9"), shown)
        agent = "unknown"
        scene.frame()
        assertNull(shown)
    }

    private fun pane(id: String) = TermSpec.Pane("Claude", "/tmp/tmux-501/default", id)

    private fun withScene(check: (ImageComposeScene) -> Unit) {
        val scene = ImageComposeScene(width = 10, height = 10, coroutineContext = Dispatchers.Unconfined) {
            val name = agent
            shown = rememberTermSearch(name) { panes[name] }.spec
        }
        try {
            check(scene)
        } finally {
            scene.close()
        }
    }

    private fun ImageComposeScene.frames() = repeat(FRAMES) { frame() }

    private fun ImageComposeScene.frame() {
        Thread.sleep(FRAME_MS)
        nanos += FRAME_MS * 1_000_000L
        render(nanos)
    }

    private companion object {
        const val FRAME_MS = 50L
        const val FRAMES = 12
    }
}
