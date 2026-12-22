package io.thernal.otto.desktop.desk

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import io.thernal.otto.core.protocol.AgentStatus
import io.thernal.otto.core.protocol.LiveState
import io.thernal.otto.desktop.board.Board
import io.thernal.otto.desktop.layout.DeskLayout
import io.thernal.otto.desktop.layout.MemoryLayoutStore
import io.thernal.otto.desktop.layout.StoredLayout
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.jetbrains.skia.EncodedImageFormat

/** Renders the window offscreen from fixed data; writes PNGs to `OTTO_SHOTS` when it is set, and is skipped without it. */
class DeskRenderTest {
    private val folder = System.getenv("OTTO_SHOTS")?.takeIf { it.isNotBlank() }?.let(::File)

    @Test
    fun `Otto's chat at 1280 by 800 in light and dark, wide and narrow`() {
        val out = folder ?: return
        out.mkdirs()
        for (isDark in listOf(false, true)) {
            val tone = if (isDark) "dark" else "light"
            shoot(out, "opens-on-otto-$tone", DeskFixtures.chats, WIDE, 800, isDark)
            shoot(out, "narrow-chat-$tone", DeskFixtures.chats, 800, 800, isDark)
            shoot(out, "page-settings-$tone", DeskFixtures.chats, WIDE, 800, isDark, DeskPage.Settings)
        }
        shoot(out, "narrow-settings-light", DeskFixtures.chats, 800, 800, isDark = false, page = DeskPage.Settings)
        shoot(out, "narrow-chat-minimum-light", DeskFixtures.chats, 480, 700, isDark = false)
    }

    @Test
    fun `the layout states in light`() {
        val out = folder ?: return
        out.mkdirs()
        val states = mapOf(
            "rail-chat-collapsed" to StoredLayout(isRail = true, isChatCollapsed = true),
            "sidebar-280-chat-560" to StoredLayout(sidebarWidth = 280, chatWidth = 560),
        )
        for ((name, stored) in states) {
            // 280 + 560 leave the main column its 520 only from 1360 wide.
            val width = if (stored.chatWidth == WIDE_CHAT) WIDER else WIDE
            shoot(out, "chat-$name-light", DeskFixtures.chats, width, 800, isDark = false, layout = DeskLayout(MemoryLayoutStore(stored)))
        }
        shoot(out, "chat-narrow-window-light", DeskFixtures.chats, 960, 800, isDark = false)
    }

    @Test
    fun `the column with agents in light and dark, wide and narrow`() {
        val out = folder ?: return
        out.mkdirs()
        val board = DeskAgentsFixtures.board
        val agent = DeskPage.Agent(DeskAgentRef("m1", "c"))
        for (isDark in listOf(false, true)) {
            val tone = if (isDark) "dark" else "light"
            shoot(out, "column-$tone", board, WIDE, 800, isDark)
            shoot(out, "column-agent-$tone", board, WIDE, 800, isDark, agent)
        }
        val parent = DeskAgentRef("m1", "b")
        shoot(out, "column-parent-light", board, WIDE, 800, isDark = false, page = DeskPage.Agent(parent))
        shoot(out, "column-subagents-light", board, WIDE, 800, isDark = false, page = DeskPage.Agent(parent), subagents = parent)
        shoot(out, "column-subagents-dark", board, WIDE, 800, isDark = true, page = DeskPage.Agent(parent), subagents = parent)
        shoot(out, "column-load-light", board, WIDE, 800, isDark = false, page = DeskPage.Load)
        shoot(out, "column-load-dark", board, WIDE, 800, isDark = true, page = DeskPage.Load)
        shoot(out, "column-load-narrow-light", board, 800, 800, isDark = false, page = DeskPage.Load)
        val over = board.copy(loads = board.loads.mapValues { it.value.copy(used = 9) })
        shoot(out, "column-load-over-light", over, WIDE, 800, isDark = false, page = DeskPage.Load)
        val folded = StoredLayout(folded = setOf("repo:m1|/Users/me/Otto app", "repo:m2|/Users/me/Atlas"))
        shoot(out, "column-folded-light", board, WIDE, 800, isDark = false, layout = DeskLayout(MemoryLayoutStore(folded)))
        shoot(out, "column-empty-light", Board(), WIDE, 800, isDark = false)
        shoot(out, "column-narrow-light", board, 800, 800, isDark = false, isListShown = true)
    }

    @Test
    fun `a finished agent in green, one in the background, and a chat with its steps folded`() {
        val out = folder ?: return
        out.mkdirs()
        val board = DeskAgentsFixtures.board
        val m1 = board.live.getValue("m1")
        val now = DeskFixtures.now.toEpochMilliseconds()
        val changed = board.copy(
            live = board.live + (
                "m1" to m1 + mapOf(
                    "a" to m1.getValue("a").copy(state = LiveState.Idle, status = AgentStatus.Pending, about = "the CI run"),
                    "d" to m1.getValue("d").copy(finishedAt = now - 1),
                )
            ),
        )
        val ref = DeskAgentRef("m1", "d")
        val line = { id: String, kind: DeskAgentLineKind, text: String -> DeskAgentLine(id, kind, text, "09:4$id") }
        val chat = DeskAgentChat(
            ref = ref,
            isLoaded = true,
            lines = listOf(
                line("1", DeskAgentLineKind.Owner, "Make the registry keep its order after a restart."),
                line("2", DeskAgentLineKind.Agent, "I'll read the registry first."),
                line("3", DeskAgentLineKind.Step, "Read src/registry.rs"),
                line("4", DeskAgentLineKind.Step, "Edit src/registry.rs"),
                line("5", DeskAgentLineKind.Step, "Bash cargo test registry"),
                line("6", DeskAgentLineKind.Agent, "Done: the registry is written in order and read back so; 14 tests pass."),
            ),
        )
        for (isDark in listOf(false, true)) {
            val tone = if (isDark) "dark" else "light"
            shoot(out, "column-finished-$tone", changed, WIDE, 800, isDark) { desk ->
                desk.copy(agents = desk.agents.marked(seen = emptyMap()))
            }
            shoot(out, "chat-folded-$tone", changed, WIDE, 800, isDark, page = DeskPage.Agent(ref)) { desk ->
                desk.copy(agents = desk.agents.marked(seen = emptyMap()), chat = chat)
            }
        }
    }

    @Test
    fun `the palette open in light and dark`() {
        val out = folder ?: return
        out.mkdirs()
        for (isDark in listOf(false, true)) {
            shoot(out, "palette-${if (isDark) "dark" else "light"}", DeskFixtures.chats, WIDE, 800, isDark, isPaletteOpen = true)
        }
    }

    @OptIn(ExperimentalComposeUiApi::class)
    private fun shoot(
        out: File,
        name: String,
        board: Board,
        width: Int,
        height: Int,
        isDark: Boolean,
        page: DeskPage = DeskPage.Chat,
        layout: DeskLayout = DeskLayout(MemoryLayoutStore()),
        isPaletteOpen: Boolean = false,
        isListShown: Boolean = false,
        subagents: DeskAgentRef? = null,
        change: (DeskState) -> DeskState = { it },
    ) {
        val desk = DeskFixtures.state(board).copy(macId = "m1").toDesk(DeskFixtures.now, DeskFixtures.timeZone).copy(appVersion = "1.0.0")
            .let(change)
        val messages = DeskFixtures.chat.toMessages(desk.waiting, DeskFixtures.timeZone)
        val ui = DeskUi().also {
            it.isPaletteOpen = isPaletteOpen
            it.isListShown = isListShown
            it.subagents = subagents
        }
        val actions = DeskActions()
        val entries = deskEntries(DeskContext(desk, page, actions, layout, ui, CoroutineScope(Dispatchers.Unconfined), DeskHost()))
        val scene = ImageComposeScene(width = width * SCALE, height = height * SCALE, density = Density(SCALE.toFloat()), coroutineContext = Dispatchers.Unconfined) {
            DeskWindow(
                desk = desk,
                page = page,
                messages = messages,
                problem = null,
                actions = actions,
                isDark = isDark,
                layout = layout,
                ui = ui,
                entries = entries,
            )
        }
        try {
            // The fonts and the glyphs load on the first frames: let them settle.
            var nanos = 0L
            repeat(FRAMES) {
                scene.render(nanos)
                nanos += FRAME_NANOS
                Thread.sleep(SETTLE_MS)
            }
            val png = scene.render(nanos).encodeToData(EncodedImageFormat.PNG)?.bytes
            assertTrue(png != null && png.isNotEmpty())
            File(out, "$name.png").writeBytes(png!!)
        } finally {
            scene.close()
        }
    }

    private companion object {
        const val WIDE = 1280
        const val WIDER = 1440
        const val WIDE_CHAT = 560
        const val SCALE = 2
        const val FRAMES = 12
        const val FRAME_NANOS = 100_000_000L
        const val SETTLE_MS = 50L
    }
}
