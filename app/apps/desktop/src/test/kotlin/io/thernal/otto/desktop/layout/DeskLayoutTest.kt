package io.thernal.otto.desktop.layout

import androidx.compose.ui.unit.dp
import java.awt.Rectangle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

class DeskLayoutTest {
    private val frame = WindowFrame(x = 40, y = 30, width = 1280, height = 828, isMaximised = true)

    @Test
    fun `what the layout keeps comes back from the store`() {
        val store = MemoryLayoutStore()
        val layout = DeskLayout(store)
        layout.dragSidebar(250.dp, window = 1600.dp, chat = 384.dp)
        layout.dragChat(500.dp, window = 1600.dp, sidebar = 250.dp)
        layout.toggleChat()
        layout.saveFrame(frame)
        val again = DeskLayout(store)
        assertEquals(250.dp, again.sidebarWidth)
        assertEquals(500.dp, again.chatWidth)
        assertTrue(again.isChatCollapsed)
        assertEquals(frame, again.frame)
    }

    @Test
    fun `a fresh store is the defaults`() {
        val layout = DeskLayout(MemoryLayoutStore())
        assertNull(layout.sidebarWidth)
        assertNull(layout.chatWidth)
        assertFalse(layout.isRail)
        assertFalse(layout.isChatCollapsed)
        assertNull(layout.frame)
    }

    @Test
    fun `the folds come back from the store`() {
        val store = MemoryLayoutStore()
        val layout = DeskLayout(store)
        layout.toggleFold("repo:m1|/a")
        layout.toggleFold("m1|b")
        layout.toggleFold("m1|b")
        assertEquals(setOf("repo:m1|/a"), DeskLayout(store).folded)
    }

    @Test
    fun `folding all keeps the other folds and the folders' names come back from the store`() {
        val store = MemoryLayoutStore()
        val layout = DeskLayout(store)
        layout.toggleFold("other")
        layout.setFolded(setOf("a", "b"), isFolded = true)
        assertEquals(setOf("other", "a", "b"), layout.folded)
        layout.setFolded(setOf("a", "b"), isFolded = false)
        assertEquals(setOf("other"), layout.folded)

        layout.renameFolder("a", "Daemon")
        layout.renameFolder("b", "Gone")
        layout.renameFolder("b", null)
        assertEquals(mapOf("a" to "Daemon"), DeskLayout(store).folderNames)
    }

    @Test
    fun `widths are clamped and a narrow sidebar snaps to the rail`() {
        assertEquals(200.dp, DeskPanes.sidebarDrag(130.dp).width)
        assertEquals(400.dp, DeskPanes.sidebarDrag(480.dp).width)
        assertEquals(240.dp, DeskPanes.sidebarDrag(240.dp).width)
        assertTrue(DeskPanes.sidebarDrag(119.dp).isRail)
        assertFalse(DeskPanes.sidebarDrag(120.dp).isRail)
        assertEquals(320.dp, DeskPanes.chatDrag(100.dp))
        assertEquals(560.dp, DeskPanes.chatDrag(900.dp))
        assertEquals(400.dp, DeskPanes.chatDrag(400.dp))
    }

    @Test
    fun `a drag under the snap makes the rail and keeps the width`() {
        val layout = DeskLayout(MemoryLayoutStore())
        layout.dragSidebar(250.dp, window = 1600.dp, chat = 384.dp)
        layout.endSidebarDrag()
        layout.dragSidebar(100.dp, window = 1600.dp, chat = 384.dp)
        assertTrue(layout.isRail)
        assertEquals(250.dp, layout.sidebarWidth)
    }

    @Test
    fun `the main column keeps its share when a drag would take it`() {
        val layout = DeskLayout(MemoryLayoutStore())
        layout.dragChat(560.dp, window = 1100.dp, sidebar = 216.dp)
        assertEquals(364.dp, layout.chatWidth)
    }

    @Test
    fun `the Otto column gives way first, then the sidebar, and the choices stay`() {
        val roomy = DeskPanes.fit(1280.dp, 216.dp, false, 384.dp, false)
        assertEquals(PanesFit(216.dp, false, 384.dp, false), roomy)
        val noChat = DeskPanes.fit(1000.dp, 280.dp, false, 384.dp, false)
        assertEquals(PanesFit(280.dp, false, 48.dp, true), noChat)
        val strip = DeskPanes.fit(860.dp, 280.dp, false, 560.dp, false)
        assertEquals(PanesFit(280.dp, false, 48.dp, true), strip)
        val narrowed = DeskPanes.fit(1280.dp, 280.dp, false, 560.dp, false)
        assertEquals(PanesFit(280.dp, false, 480.dp, false), narrowed)
        val stripAndNarrow = DeskPanes.fit(840.dp, 280.dp, false, 560.dp, false)
        assertEquals(PanesFit(272.dp, false, 48.dp, true), stripAndNarrow)
        val rail = DeskPanes.fit(600.dp, 280.dp, false, 560.dp, false)
        assertEquals(PanesFit(72.dp, true, 48.dp, true), rail)
        for (window in listOf(640, 840, 900, 1000, 1280, 1600)) {
            val fit = DeskPanes.fit(window.dp, 280.dp, false, 560.dp, false)
            assertTrue(window.dp - fit.sidebarWidth - fit.chatWidth >= DeskPanes.MainMin, "at $window")
        }
    }

    @Test
    fun `a drag that ends on the rail keeps the width it began with`() {
        val layout = DeskLayout(MemoryLayoutStore())
        layout.dragSidebar(240.dp, 1280.dp, 384.dp)
        layout.endSidebarDrag()
        for (raw in listOf(200, 176, 150, 100)) {
            layout.dragSidebar(raw.dp, 1280.dp, 384.dp)
        }
        layout.endSidebarDrag()
        assertTrue(layout.isRail)
        assertEquals(240.dp, layout.sidebarWidth)
    }

    @Test
    fun `reset puts panes back and leaves the frame`() {
        val store = MemoryLayoutStore()
        val layout = DeskLayout(store)
        layout.dragSidebar(260.dp, window = 1600.dp, chat = 384.dp)
        layout.dragChat(480.dp, window = 1600.dp, sidebar = 260.dp)
        layout.toggleSidebar()
        layout.toggleChat()
        layout.saveFrame(frame)
        layout.resetLayout()
        assertEquals(StoredLayout(frame = frame), store.load())
        assertNull(layout.sidebarWidth)
    }

    @Test
    fun `a double click resets one pane`() {
        val layout = DeskLayout(MemoryLayoutStore())
        layout.dragSidebar(260.dp, window = 1600.dp, chat = 384.dp)
        layout.dragChat(480.dp, window = 1600.dp, sidebar = 260.dp)
        layout.resetChat()
        assertNull(layout.chatWidth)
        assertEquals(260.dp, layout.sidebarWidth)
        layout.resetSidebar()
        assertNull(layout.sidebarWidth)
    }

    @Test
    fun `a drag writes once after it settles`() {
        val store = MemoryLayoutStore()
        val scope = CoroutineScope(Dispatchers.Default)
        val layout = DeskLayout(store, scope, debounce = DEBOUNCE)
        repeat(DRAGS) { layout.dragChat((400 + it).dp, window = 1600.dp, sidebar = 216.dp) }
        assertEquals(0, store.saves)
        Thread.sleep(SETTLE_MS)
        assertEquals(1, store.saves)
        assertEquals(DeskLayout(store).chatWidth, (400 + DRAGS - 1).dp)
    }

    @Test
    fun `a frame is restored only inside a connected screen`() {
        val screens = listOf(Rectangle(0, 0, 1920, 1080), Rectangle(1920, 0, 1280, 800))
        assertTrue(WindowFrame(100, 100, 1280, 828).fits(screens))
        assertTrue(WindowFrame(2000, 10, 1000, 700).fits(screens))
        assertFalse(WindowFrame(3000, 100, 1280, 828).fits(screens))
        assertFalse(WindowFrame(100, 100, 1280, 828).fits(emptyList()))
    }

    private companion object {
        val DEBOUNCE = kotlin.time.Duration.parse("100ms")
        const val DRAGS = 20
        const val SETTLE_MS = 600L
    }
}
