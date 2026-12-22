package io.thernal.otto.desktop.desk

import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import io.thernal.otto.core.daemon.HostOs
import io.thernal.otto.desktop.layout.DeskLayout
import io.thernal.otto.desktop.layout.MemoryLayoutStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

/** Every key of the design's map that the column owns: with ⌘ on a Mac and Ctrl elsewhere, and the bare arrows. */
@OptIn(InternalComposeUiApi::class)
class DeskColumnKeysTest {
    private val desk = DeskAgentsFixtures.desk
    private val layout = DeskLayout(MemoryLayoutStore())
    private val ui = DeskUi()
    private var page: DeskPage = DeskPage.Chat
    private var isWindowClosed = false
    private val actions = DeskActions(onPage = { page = it })

    private fun entries() = deskEntries(
        DeskContext(
            desk, page, actions, layout, ui, CoroutineScope(Dispatchers.Unconfined),
            DeskHost(onCloseWindow = { isWindowClosed = true }),
        ),
    )

    private fun press(key: Key, isShift: Boolean = false, os: HostOs = HostOs.Linux): String? {
        val event = KeyEvent(
            key = key,
            type = KeyEventType.KeyDown,
            isCtrlPressed = os != HostOs.MacOs,
            isMetaPressed = os == HostOs.MacOs,
            isShiftPressed = isShift,
        )
        val entry = deskShortcut(event, entries(), os)
        entry?.run?.invoke()
        return entry?.id
    }

    private fun arrow(key: Key): Boolean =
        columnKey(KeyEvent(key = key, type = KeyEventType.KeyDown), DeskNavigator(desk.agents, page, actions, layout, ui))

    private fun opened(): String? = (page as? DeskPage.Agent)?.ref?.sessionId

    @Test
    fun `every command key of the map is bound, with Ctrl off a Mac`() {
        page = DeskPage.Agent(DeskAgentRef("m1", "d"))
        val chords = entries().mapNotNull { entry -> entry.chord?.let { it.label(HostOs.Linux) to entry.id } }.toMap()
        val map = mapOf(
            "Ctrl+1" to "go-chat",
            "Ctrl+2" to "agent-2",
            "Ctrl+5" to "agent-5",
            "Ctrl+J" to "needs",
            "Ctrl+N" to "new-agent",
            "Ctrl+Shift+N" to "new-agent-here",
            "Ctrl+Shift+K" to "agent-clear",
            "Ctrl+W" to "agent-close",
            "Ctrl+I" to "agent-info",
            "Ctrl+L" to "go-load",
            "Ctrl+Shift+F" to "go-archive",
            "Ctrl+," to "go-settings",
        )
        map.forEach { (chord, id) -> assertEquals(id, chords[chord], chord) }
        assertEquals("⌘⇧F", entries().first { it.id == "go-archive" }.chord?.label(HostOs.MacOs))
    }

    @Test
    fun `the numbers open Otto and the listed agents in order, never a subagent, unfolding what hides one`() {
        layout.toggleFold("repo:m1|/Users/me/Otto app")
        assertEquals("agent-3", press(Key.Three))
        assertEquals("b", opened())
        assertTrue(layout.folded.isEmpty())
        press(Key.Two, os = HostOs.MacOs)
        assertEquals("a", opened())
        assertEquals("go-chat", press(Key.One))
        assertTrue(ui.isComposerFocusWanted)
    }

    @Test
    fun `J walks what needs you, oldest first and round again`() {
        val walked = List(3) {
            press(Key.J)
            opened()
        }
        assertEquals(listOf("c", "b", "c"), walked)
    }

    @Test
    fun `load, archive, settings and a new agent lead where they say`() {
        press(Key.L)
        assertEquals(DeskPage.Load, page)
        press(Key.F, isShift = true)
        assertEquals(DeskPage.Archive, page)
        press(Key.Comma)
        assertEquals(DeskPage.Settings, page)
        press(Key.N)
        assertEquals(DeskPage.NewAgent(), page)
    }

    @Test
    fun `clear, close and info are the open agent's, and W closes the window only without one`() {
        assertNull(press(Key.K, isShift = true))
        assertNull(press(Key.I))
        assertEquals("close-window", press(Key.W))
        assertTrue(isWindowClosed)
        isWindowClosed = false
        page = DeskPage.Agent(DeskAgentRef("m1", "d"))
        assertEquals("agent-close", press(Key.W))
        assertTrue(!isWindowClosed)
        assertEquals(DeskAgentConfirm(DeskAgentRef("m1", "d"), isClose = true), ui.confirm)
        ui.confirm = null
        press(Key.K, isShift = true)
        assertEquals(DeskAgentConfirm(DeskAgentRef("m1", "d"), isClose = false), ui.confirm)
        press(Key.I)
        assertEquals("d", ui.info?.sessionId)
        assertEquals("new-agent-here", press(Key.N, isShift = true))
        assertEquals(DeskPage.NewAgent(macId = "m1", path = "~/Otto mac"), page)
    }

    @Test
    fun `the arrows move over the rows, enter opens, left and right fold`() {
        arrow(Key.DirectionDown)
        assertEquals("repo:m1|/Users/me/Otto app", ui.cursor)
        arrow(Key.DirectionDown)
        assertEquals("m1|a", ui.cursor)
        arrow(Key.DirectionDown)
        assertEquals("m1|b", ui.cursor)
        arrow(Key.DirectionDown)
        // The agent Agent 2 started is no row: the next one is the next folder.
        assertEquals("repo:m1|/Users/me/Otto mac", ui.cursor)
        arrow(Key.DirectionUp)
        // An agent has nothing to fold: left goes to its folder, left again folds it.
        arrow(Key.DirectionLeft)
        assertEquals("repo:m1|/Users/me/Otto app", ui.cursor)
        arrow(Key.DirectionLeft)
        assertTrue("repo:m1|/Users/me/Otto app" in layout.folded)
        arrow(Key.DirectionDown)
        assertEquals("repo:m1|/Users/me/Otto mac", ui.cursor)
        arrow(Key.DirectionUp)
        arrow(Key.DirectionRight)
        assertTrue(layout.folded.isEmpty())
        // Right on an agent folds nothing.
        arrow(Key.DirectionDown)
        arrow(Key.DirectionDown)
        arrow(Key.DirectionRight)
        assertEquals("m1|b", ui.cursor)
        arrow(Key.Enter)
        assertEquals("b", opened())
        repeat(20) { arrow(Key.DirectionDown) }
        assertEquals("settings", ui.cursor)
        arrow(Key.Enter)
        assertEquals(DeskPage.Settings, page)
    }

    @Test
    fun `the column lists the selected computer's folders and agents only, with no subagent`() {
        val agents = desk.agents
        val studio = columnRows(agents, emptySet(), agents.tabOf("m1")).map { it.key }
        assertEquals(
            listOf(
                "otto", "repo:m1|/Users/me/Otto app", "m1|a", "m1|b", "repo:m1|/Users/me/Otto mac", "m1|d",
                "archive", "settings",
            ),
            studio,
        )
        val tower = columnRows(agents, emptySet(), agents.tabOf("m2")).map { it.key }
        assertEquals(listOf("otto", "repo:m2|/Users/me/Atlas", "m2|e", "archive", "settings"), tower)
        val folded = columnRows(agents, setOf("repo:m1|/Users/me/Otto app"), agents.tabOf("m1")).map { it.key }
        assertEquals(
            listOf("otto", "repo:m1|/Users/me/Otto app", "repo:m1|/Users/me/Otto mac", "m1|d", "archive", "settings"),
            folded,
        )
    }

    @Test
    fun `an agent opens on its computer's tab`() {
        DeskNavigator(desk.agents, page, actions, layout, ui).openAgent(DeskAgentRef("m2", "e"))
        assertEquals("m2", ui.computer)
        assertEquals("m2", DeskNavigator(desk.agents, page, actions, layout, ui).tab?.id)
        assertEquals("e", opened())
    }

    @Test
    fun `a subagent opens by its ref and stands on its root's row, and back returns to the parent with its subagents open`() {
        DeskNavigator(desk.agents, page, actions, layout, ui).openSubagent(DeskAgentRef("m1", "c"))
        assertEquals("c", opened())
        assertEquals("m1|b", ui.cursor)
        assertNull(ui.subagents)
        assertTrue(DeskNavigator(desk.agents, page, actions, layout, ui).backToParent())
        assertEquals("b", opened())
        assertEquals(DeskAgentRef("m1", "b"), ui.subagents)
        // The parent has none above it: nothing to go back to.
        assertTrue(!DeskNavigator(desk.agents, page, actions, layout, ui).backToParent())
    }

    @Test
    fun `an arrow with the command key is not the column's`() {
        val event = KeyEvent(key = Key.DirectionDown, type = KeyEventType.KeyDown, isCtrlPressed = true)
        assertTrue(!columnKey(event, DeskNavigator(desk.agents, page, actions, layout, ui)))
    }
}
