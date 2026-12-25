package io.thernal.otto.desktop.home

import androidx.compose.ui.input.key.Key
import io.thernal.otto.core.daemon.HostOs
import io.thernal.otto.core.designsystem.components.ot.OtStateKind
import io.thernal.otto.desktop.desk.DeskChord
import java.awt.Label
import java.awt.event.InputEvent
import java.awt.event.KeyEvent
import java.util.prefs.Preferences
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The window's shortcuts: what each opens, which press is whose, and when the keys are shown. */
class HomeKeysTest {
    private val prefs = Preferences.userRoot().node("io/thernal/otto/test-home-${System.nanoTime()}")
    private val state = HomeState(prefs)
    private val asking = term("asking", OtStateKind.Ask)
    private val finished = term("finished", OtStateKind.Done).copy(finishedAt = 1L)
    private val working = term("working", OtStateKind.Work)
    private val look = HomeLook(key = "look", kind = OtStateKind.Term, title = "finished", line = "", at = 1L, term = finished)
    private val app = group("app", listOf(asking, finished))
    private val mac = group("mac", listOf(working))
    private val data = HomeData(devices = listOf(HomeDevice("m", "Home", isHere = true, isOffline = false, groups = listOf(app, mac))), asks = listOf(asking), looks = listOf(look))
    private val terminals = TermHost(colors = { error("no terminal here") }, onEnd = {}, canStart = false)

    @AfterTest
    fun forget() {
        prefs.removeNode()
    }

    @Test
    fun `the number keys open the column's rows from its top`() {
        press("row-1")
        assertEquals(HomePage.Group(app.key), state.page)
        assertEquals(asking.key, state.tabOf[app.key])
        press("row-2")
        assertEquals(finished.key, state.tabOf[app.key])
        // The two that wait, then the column's terminals: a row that is there twice has one key.
        press("row-4")
        assertEquals(HomePage.Group(mac.key), state.page)
    }

    @Test
    fun `Esc goes back over the pages, and stays a terminal's own`() {
        state.page = HomePage.Group(app.key)
        assertFalse(state.isPageLeft)
        state.page = HomePage.Settings
        state.page = HomePage.Trees
        assertTrue(state.isPageLeft)
        state.back()
        assertEquals(HomePage.Settings, state.page)
        state.back()
        assertEquals(HomePage.Group(app.key), state.page)
        state.back()
        assertEquals(HomePage.Otto, state.page)
        state.back()
        assertEquals(HomePage.Otto, state.page)
    }

    @Test
    fun `back and forward go over the terminals shown, not only the pages`() {
        press("row-1")
        press("next-tab")
        press("row-4")
        press("back")
        assertEquals(HomePage.Group(app.key), state.page)
        assertEquals(finished.key, state.tabOf[app.key])
        press("back")
        assertEquals(asking.key, state.tabOf[app.key])
        press("forward")
        press("forward")
        assertEquals(HomePage.Group(mac.key), state.page)
        assertFalse(entries().single { it.id == "forward" }.isEnabled)
        press("back")
        state.page = HomePage.Settings
        assertFalse(entries().single { it.id == "forward" }.isEnabled)
    }

    @Test
    fun `the way back passes over a terminal that is closed`() {
        press("row-1")
        press("next-tab")
        press("row-4")
        val left = data.copy(devices = data.devices.map { it.copy(groups = listOf(app.copy(terms = listOf(asking)), mac)) }, looks = emptyList())
        state.back(left::has)
        assertEquals(asking.key, state.tabOf[app.key])
    }

    @Test
    fun `the text grows by a point, within its bounds, and is kept`() {
        press("text-bigger")
        assertEquals(HomeState.TEXT_SIZE + 1, HomeState(prefs).textSize)
        repeat(40) { press("text-smaller") }
        assertTrue(state.textSize >= 8f)
        press("text-actual")
        assertEquals(HomeState.TEXT_SIZE, state.textSize)
    }

    @Test
    fun `plus is pressed with Shift or without, and on the number pad`() {
        val meta = InputEvent.META_DOWN_MASK
        assertTrue(HomeChords.TextBigger.isPressedBy(key(KeyEvent.VK_EQUALS, meta), HostOs.MacOs))
        assertTrue(HomeChords.TextBigger.isPressedBy(key(KeyEvent.VK_EQUALS, meta or InputEvent.SHIFT_DOWN_MASK), HostOs.MacOs))
        assertTrue(HomeChords.TextBigger.isPressedBy(key(KeyEvent.VK_ADD, meta), HostOs.MacOs))
        assertTrue(HomeChords.TextSmaller.isPressedBy(key(KeyEvent.VK_SUBTRACT, meta), HostOs.MacOs))
        assertFalse(HomeChords.TextSmaller.isPressedBy(key(KeyEvent.VK_MINUS, 0), HostOs.MacOs))
        assertEquals("⌘+", HomeChords.TextBigger.label(HostOs.MacOs))
    }

    @Test
    fun `a folded section's rows have no key`() {
        state.openSections[SECTION_WAITING] = false
        assertEquals(listOf("asking", "finished", "working"), entries().filter { it.id.startsWith("row-") }.map { it.label })
    }

    @Test
    fun `the next tab after the last is the first`() {
        press("row-1")
        press("next-tab")
        assertEquals(finished.key, state.tabOf[app.key])
        press("next-tab")
        assertEquals(asking.key, state.tabOf[app.key])
        press("previous-tab")
        assertEquals(finished.key, state.tabOf[app.key])
    }

    @Test
    fun `no two entries share a chord`() {
        press("row-1")
        val chords = (entries() + windowEntries({}, {}, {})).mapNotNull { it.chord }
        assertEquals(chords.distinct(), chords)
    }

    @Test
    fun `a chord is pressed whole, with nothing more held`() {
        val close = DeskChord(Key.W)
        assertTrue(close.isPressedBy(key(KeyEvent.VK_W, InputEvent.META_DOWN_MASK), HostOs.MacOs))
        assertFalse(close.isPressedBy(key(KeyEvent.VK_W, InputEvent.META_DOWN_MASK or InputEvent.SHIFT_DOWN_MASK), HostOs.MacOs))
        assertFalse(close.isPressedBy(key(KeyEvent.VK_W, InputEvent.CTRL_DOWN_MASK), HostOs.MacOs))
        val tab = DeskChord(Key.One, isControl = true)
        assertEquals("⌃1", tab.label(HostOs.MacOs))
        assertEquals("Alt+1", tab.label(HostOs.Linux))
        assertTrue(tab.isPressedBy(key(KeyEvent.VK_1, InputEvent.CTRL_DOWN_MASK), HostOs.MacOs))
        assertTrue(tab.isPressedBy(key(KeyEvent.VK_1, InputEvent.ALT_DOWN_MASK), HostOs.Linux))
        assertFalse(tab.isPressedBy(key(KeyEvent.VK_1, InputEvent.META_DOWN_MASK), HostOs.MacOs))
    }

    @Test
    fun `the menu bar is drawn again only when what it says changes`() {
        val keys = HomeKeys()
        keys.update(entries())
        val drawn = keys.entries
        keys.update(entries())
        assertTrue(drawn === keys.entries)
        press("row-1")
        keys.update(entries())
        assertFalse(drawn === keys.entries)
        assertNotNull(keys.pressed { it == HomeChords.NewTerminal })
    }

    @Test
    fun `the keys show while the command key is held alone`() {
        val hold = CommandHold(HostOs.MacOs)
        hold.hear(key(KeyEvent.VK_META, InputEvent.META_DOWN_MASK))
        assertTrue(hold.isHeld)
        hold.hear(key(KeyEvent.VK_SHIFT, InputEvent.META_DOWN_MASK))
        assertTrue(hold.isHeld)
        hold.hear(key(KeyEvent.VK_C, InputEvent.META_DOWN_MASK))
        assertFalse(hold.isHeld)
        // Still down and repeating: not a new hold.
        hold.hear(key(KeyEvent.VK_META, InputEvent.META_DOWN_MASK))
        assertFalse(hold.isHeld)
        hold.hear(key(KeyEvent.VK_META, 0, KeyEvent.KEY_RELEASED))
        hold.hear(key(KeyEvent.VK_META, InputEvent.META_DOWN_MASK))
        assertTrue(hold.isHeld)
    }

    @Test
    fun `a second click on a row soon after the first writes its name`() {
        var opened = 0
        var named = 0
        val click = { row: String -> state.pick(row, listOf("a", "b"), onAgain = { named++ }) { opened++ } }
        click("a")
        click("b")
        assertEquals(2 to 0, opened to named)
        click("b")
        assertEquals(2 to 1, opened to named)
        click("b")
        assertEquals(3 to 1, opened to named)
    }

    @Test
    fun `a name written is kept, an empty one gives the thing its own back`() {
        state.editing = HomeEdit("t:" + finished.key)
        assertNull(renameOf("t:" + working.key, state))
        assertNotNull(renameOf("t:" + finished.key, state)).onDone("Mine")
        assertEquals("Mine", HomeState(prefs).names["t:" + finished.key])
        assertNull(state.editing)
        state.editing = HomeEdit("t:" + finished.key)
        assertNotNull(renameOf("t:" + finished.key, state)).onDone("")
        assertNull(state.names["t:" + finished.key])
    }

    private fun entries() = homeEntries(data, state, terminals)

    private fun press(id: String) = entries().single { it.id == id }.run()

    private fun key(code: Int, held: Int, id: Int = KeyEvent.KEY_PRESSED) = KeyEvent(source, id, 0L, held, code, KeyEvent.CHAR_UNDEFINED)

    private fun term(key: String, kind: OtStateKind) = HomeTerm(key = key, title = key, state = kind, now = "", kind = TermKind.Claude)

    private fun group(name: String, terms: List<HomeTerm>) =
        HomeGroup(key = "m/$name", project = name, name = name, path = "~/$name", macId = "m", branch = null, terms = terms)

    private companion object {
        val source = Label()
    }
}
