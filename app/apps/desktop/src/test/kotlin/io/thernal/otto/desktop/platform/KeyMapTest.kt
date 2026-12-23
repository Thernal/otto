package io.thernal.otto.desktop.platform

import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyShortcut
import io.thernal.otto.core.daemon.HostOs
import io.thernal.otto.desktop.desk.DeskChord
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(InternalComposeUiApi::class)
class KeyMapTest {
    private val others = listOf(HostOs.Linux, HostOs.Windows)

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
}
