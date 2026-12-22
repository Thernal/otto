package io.thernal.otto.desktop.platform

import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.KeyShortcut
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Search
import io.thernal.otto.core.daemon.HostOs
import io.thernal.otto.desktop.desk.DeskChord
import io.thernal.otto.desktop.desk.DeskEntry
import io.thernal.otto.desktop.desk.DeskGroup
import io.thernal.otto.desktop.desk.DeskMenu
import io.thernal.otto.desktop.desk.deskShortcut
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@OptIn(InternalComposeUiApi::class)
class KeyMapTest {
    private val others = listOf(HostOs.Linux, HostOs.Windows)

    private fun entry(
        id: String,
        chord: DeskChord,
        isEnabled: Boolean = true,
    ) = DeskEntry(
        id = id,
        label = id,
        icon = Lucide.Search,
        group = DeskGroup.Do,
        menu = DeskMenu.Edit,
        run = {},
        chord = chord,
        isEnabled = isEnabled,
    )

    private val entries = listOf(
        entry("find", DeskChord(Key.F)),
        entry("shifted", DeskChord(Key.M, isShift = true)),
        entry("off", DeskChord(Key.Period), isEnabled = false),
    )

    private fun press(
        key: Key,
        isMeta: Boolean = false,
        isCtrl: Boolean = false,
        isShift: Boolean = false,
        type: KeyEventType = KeyEventType.KeyDown,
    ) = KeyEvent(key = key, type = type, isMetaPressed = isMeta, isCtrlPressed = isCtrl, isShiftPressed = isShift)

    @Test
    fun `a Mac writes the command key and registers Meta`() {
        val chord = DeskChord(Key.M, isShift = true)
        assertEquals("⌘⇧M", chord.label(HostOs.MacOs))
        assertEquals("⌘↵", DeskChord(Key.Enter).label(HostOs.MacOs))
        val registered = KeyShortcut(Key.M, meta = true, shift = true)
        assertEquals(registered.toString(), chord.shortcut(HostOs.MacOs).toString())
    }

    @Test
    fun `Linux and Windows write Ctrl and register it`() {
        others.forEach { os ->
            val chord = DeskChord(Key.M, isShift = true)
            assertEquals("Ctrl+Shift+M", chord.label(os))
            assertEquals("Ctrl+Alt+,", DeskChord(Key.Comma, isAlt = true).label(os))
            assertEquals("Ctrl+Enter", DeskChord(Key.Enter).label(os))
            assertEquals(KeyShortcut(Key.M, ctrl = true, shift = true).toString(), chord.shortcut(os).toString())
        }
    }

    @Test
    fun `the window's keys take Ctrl off a Mac and the whole chord`() {
        others.forEach { os ->
            assertEquals("find", deskShortcut(press(Key.F, isCtrl = true), entries, os)?.id)
            assertEquals("shifted", deskShortcut(press(Key.M, isCtrl = true, isShift = true), entries, os)?.id)
            assertNull(deskShortcut(press(Key.F, isMeta = true), entries, os))
            assertNull(deskShortcut(press(Key.F), entries, os))
            assertNull(deskShortcut(press(Key.M, isCtrl = true), entries, os))
            assertNull(deskShortcut(press(Key.Period, isCtrl = true), entries, os))
            assertNull(deskShortcut(press(Key.F, isCtrl = true, type = KeyEventType.KeyUp), entries, os))
        }
        assertEquals("find", deskShortcut(press(Key.F, isMeta = true), entries, HostOs.MacOs)?.id)
        assertNull(deskShortcut(press(Key.F, isCtrl = true), entries, HostOs.MacOs))
    }
}
