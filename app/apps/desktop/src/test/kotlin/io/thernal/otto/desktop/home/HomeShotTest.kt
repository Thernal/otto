package io.thernal.otto.desktop.home

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import io.thernal.otto.core.designsystem.components.ot.LocalOtTooltip
import io.thernal.otto.core.designsystem.foundation.ot.OtDevice
import io.thernal.otto.core.designsystem.foundation.ot.OtThemeProvider
import io.thernal.otto.core.protocol.AgentRepoDto
import io.thernal.otto.core.protocol.LiveSessionDto
import io.thernal.otto.core.protocol.LiveState
import io.thernal.otto.core.protocol.MacDto
import io.thernal.otto.desktop.board.Board
import io.thernal.otto.desktop.board.BoardState
import io.thernal.otto.core.daemon.CommandResult
import io.thernal.otto.desktop.desk.toDeskDevices
import io.thernal.otto.desktop.settings.ThemeChoice
import java.io.File
import java.util.prefs.Preferences
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlinx.coroutines.Dispatchers
import org.jetbrains.skia.EncodedImageFormat

/** Pictures of the window over two computers' made-up work, for the eye: set OTTO_SHOTS to a folder. */
class HomeShotTest {
    private val folder = System.getenv("OTTO_SHOTS")?.takeIf { it.isNotBlank() }?.let(::File)

    @Test
    fun `the column's tree, a terminal and a new agent`() {
        val out = folder ?: return
        out.mkdirs()
        val board = BoardState(
            board = Board(
                macs = mapOf("w" to mac("Work"), "h" to mac("Home")),
                live = mapOf(
                    "w" to mapOf(
                        "a" to agent("Atlas", "server", "Card limits screen", LiveState.Working),
                        "b" to agent("Atlas", "server", "Fix the login crash", LiveState.Asks),
                        "c" to agent("Atlas", "design", "Button tokens", LiveState.Idle).copy(finishedAt = System.currentTimeMillis() - 60_000),
                        "d" to agent("Pay", "app", "Release notes", LiveState.Idle),
                    ),
                    "h" to mapOf("e" to agent("Otto", "app", "Phone scroll", LiveState.Asks)),
                ),
            ),
            macId = "w",
            isConnected = true,
        )
        for (isDark in listOf(true, false)) {
            val tone = if (isDark) "dark" else "light"
            shoot(out, "tree-$tone", board, isDark) { it.page = HomePage.Group("w/Atlas") }
            shoot(out, "tree-both-$tone", board, isDark) { state ->
                state.toggleProject(deviceFold("h"), isActive = false)
                state.openProject("~/code/tool", "~/code/tool")
                state.page = HomePage.Group("w/~/code/tool")
            }
            shoot(out, "new-agent-$tone", board, isDark) { state ->
                state.draft = AgentDraft(task = "The card limits screen forgets what was typed when it turns.\n\nKeep it, and add a test.", macId = "w", project = "Atlas", path = "~/Atlas/server")
                state.page = HomePage.NewAgent
            }
            shoot(out, "reply-$tone", board, isDark) { it.showReply("w/Atlas", "w/c") }
            shoot(out, "settings-$tone", board, isDark) { it.page = HomePage.Settings }
            shoot(out, "new-agent-place-$tone", board, isDark) { state ->
                state.page = HomePage.NewAgent
                state.menu = HomeMenu.Draft(IntOffset(MENU_X, MENU_Y), DraftPart.Place)
            }
        }
    }

    private fun shoot(out: File, name: String, board: BoardState, isDark: Boolean, arrange: (HomeState) -> Unit) {
        val scratch = Preferences.userRoot().node("io/thernal/otto/test-shots-${System.nanoTime()}")
        val state = HomeState(scratch).also(arrange)
        val scene = ImageComposeScene(width = WIDTH, height = HEIGHT, density = Density(1f), coroutineContext = Dispatchers.Unconfined) {
            OtThemeProvider(isDark = isDark, device = OtDevice.Desk) {
                DeskOverlays {
                    CompositionLocalProvider(LocalOtTooltip provides { _, content -> content() }) {
                        HomeWindow(boardState = board, command = { name, _ -> if (name == "lastReply") CommandResult.Done(REPLY) else CommandResult.Failed("a picture") }, state = state, startsTerminals = false) {
                            SettingsPage(state, ThemeChoice.Dark, board.toDeskDevices(Clock.System.now()), SettingsActions())
                        }
                    }
                }
            }
        }
        try {
            repeat(FRAMES) { frame ->
                scene.render(frame * FRAME_NANOS)
                Thread.sleep(SETTLE_MS)
            }
            val png = scene.render(FRAMES * FRAME_NANOS).encodeToData(EncodedImageFormat.PNG)?.bytes
            assertTrue(png != null && png.isNotEmpty())
            File(out, "$name.png").writeBytes(png)
        } finally {
            scene.close()
            scratch.removeNode()
        }
    }

    private fun mac(name: String) = MacDto(name = name, startedAt = 1L, lastSeenAt = System.currentTimeMillis())

    private fun agent(hub: String, repo: String, title: String, state: LiveState) = LiveSessionDto(
        accountId = "a",
        alias = "work",
        project = hub,
        cwd = "~/$hub/$repo",
        state = state,
        name = title,
        branch = "feature/limits",
        since = 1L,
        lastLine = "Which of the two screens keeps the old limit?",
        repo = AgentRepoDto(hub = hub, name = "$hub · $repo", path = "~/$hub/$repo"),
        updatedAt = 1L,
    )

    private companion object {
        const val REPLY = """{"messages":[{"id":"1","text":"Three tokens decide a button:\n\n- its ground\n- its edge\n- its word\n\nThe edge goes first."}]}"""
        const val WIDTH = 1280
        const val HEIGHT = 800
        const val MENU_X = 560
        const val MENU_Y = 420
        const val FRAMES = 20
        const val FRAME_NANOS = 100_000_000L
        const val SETTLE_MS = 30L
    }
}
