package io.thernal.otto.desktop.home

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import io.thernal.otto.core.daemon.HostOs
import io.thernal.otto.core.designsystem.components.ot.LocalOtTooltip
import io.thernal.otto.core.designsystem.foundation.ot.OtDevice
import io.thernal.otto.core.designsystem.foundation.ot.OtThemeProvider
import io.thernal.otto.desktop.board.BoardModel
import io.thernal.otto.desktop.board.BoardState
import java.awt.Label
import java.awt.event.InputEvent
import java.awt.event.KeyEvent
import java.io.File
import java.util.prefs.Preferences
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.jetbrains.skia.EncodedImageFormat

/**
 * Renders the window offscreen from this computer's daemon, as it is now; writes PNGs to `OTTO_SHOTS`. Skipped without
 * `OTTO_SHOTS` and `OTTO_LIVE`: it needs a daemon, and what it draws changes with it. The terminals do not start.
 */
class HomeLiveRenderTest {
    private val folder = System.getenv("OTTO_SHOTS")?.takeIf { it.isNotBlank() && System.getenv("OTTO_LIVE") == "1" }?.let(::File)

    @Test
    fun `the window on this computer's daemon`() {
        val out = folder ?: return
        out.mkdirs()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val board = BoardModel(scope).also(BoardModel::start)
        try {
            val deadline = System.currentTimeMillis() + CONNECT_MS
            while (System.currentTimeMillis() < deadline && (!board.state.value.isConnected || board.state.value.board.live.isEmpty())) Thread.sleep(POLL_MS)
            val live = board.state.value
            val first = live.board.toHome(live.macId, true, System.currentTimeMillis(), emptyMap(), emptyMap(), emptySet())
            for (isDark in listOf(true, false)) {
                val tone = if (isDark) "dark" else "light"
                shoot(out, "home-otto-$tone", live, board, isDark) { it.page = HomePage.Otto }
                first.groups.firstOrNull()?.let { group -> shoot(out, "home-group-$tone", live, board, isDark) { it.page = HomePage.Group(group.key) } }
                first.groups.firstOrNull()?.let { group ->
                    shoot(out, "home-menu-$tone", live, board, isDark) {
                        it.page = HomePage.Group(group.key)
                        it.menu = HomeMenu.Row(IntOffset(MENU_X, MENU_Y), MenuTarget.Group(group.key))
                    }
                    // The command key held down: the key of everything in sight.
                    val held = CommandHold(HostOs.MacOs).apply { hear(commandDown()) }
                    shoot(out, "home-keys-$tone", live, board, isDark, hold = held) { it.page = HomePage.Group(group.key) }
                    shoot(out, "home-rename-$tone", live, board, isDark) { state ->
                        state.page = HomePage.Group(group.key)
                        first.looks.firstNotNullOfOrNull { look -> look.term }?.let { state.editing = HomeEdit("t:" + it.key) }
                    }
                    shoot(out, "home-later-$tone", live, board, isDark) { state ->
                        state.page = HomePage.Group(group.key)
                        first.looks.drop(1).take(2).forEach { state.markLater(listOf(it.key), isLater = true) }
                        first.groups.flatMap { it.terms }.filter { it.kind != TermKind.Shell }.drop(LATER_FROM).forEach { state.markRead(lookKey(it)) }
                    }
                }
            }
            shoot(out, "home-trees-dark", live, board, true, waitMs = TREES_MS) { it.page = HomePage.Trees }
            shoot(out, "home-archive-dark", live, board, true) {
                it.page = HomePage.Otto
                if (!it.isOpen(SECTION_ARCHIVE)) it.openSections[SECTION_ARCHIVE] = true
            }
        } finally {
            scope.cancel()
        }
    }

    private fun shoot(out: File, name: String, live: BoardState, board: BoardModel, isDark: Boolean, waitMs: Long = 0, hold: CommandHold = CommandHold(), arrange: (HomeState) -> Unit) {
        // The owner's own arrangement, on a copy: what a picture opens or marks must not change their window.
        val own = Preferences.userRoot().node("io/thernal/otto/home")
        val scratch = Preferences.userRoot().node("io/thernal/otto/test-shots-${System.nanoTime()}")
        own.keys().forEach { key -> scratch.put(key, own.get(key, "")) }
        val state = HomeState(scratch).also(arrange)
        val scene = ImageComposeScene(width = WIDTH * SCALE, height = HEIGHT * SCALE, density = Density(SCALE.toFloat()), coroutineContext = Dispatchers.Unconfined) {
            OtThemeProvider(isDark = isDark, device = OtDevice.Desk) {
                DeskOverlays {
                    CompositionLocalProvider(LocalOtTooltip provides { _, content -> content() }) {
                        HomeWindow(boardState = live, command = board::command, state = state, startsTerminals = false, hold = hold)
                    }
                }
            }
        }
        try {
            var nanos = 0L
            val until = System.currentTimeMillis() + waitMs
            var frames = 0
            while (frames < FRAMES || System.currentTimeMillis() < until) {
                scene.render(nanos)
                nanos += FRAME_NANOS
                Thread.sleep(SETTLE_MS)
                frames++
            }
            val png = scene.render(nanos).encodeToData(EncodedImageFormat.PNG)?.bytes
            assertTrue(png != null && png.isNotEmpty())
            File(out, "$name.png").writeBytes(png!!)
        } finally {
            scene.close()
            scratch.removeNode()
        }
    }

    private fun commandDown() = KeyEvent(Label(), KeyEvent.KEY_PRESSED, 0L, InputEvent.META_DOWN_MASK, KeyEvent.VK_META, KeyEvent.CHAR_UNDEFINED)

    private companion object {
        const val LATER_FROM = 3
        const val WIDTH = 1440
        const val MENU_X = 120
        const val MENU_Y = 180
        const val HEIGHT = 900
        const val SCALE = 1
        const val FRAMES = 30
        const val FRAME_NANOS = 100_000_000L
        const val SETTLE_MS = 60L
        const val CONNECT_MS = 15_000L
        const val POLL_MS = 200L
        const val TREES_MS = 45_000L
    }
}
