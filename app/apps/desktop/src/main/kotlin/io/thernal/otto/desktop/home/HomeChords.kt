package io.thernal.otto.desktop.home

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.nativeKeyCode
import io.thernal.otto.core.daemon.HostOs
import io.thernal.otto.desktop.desk.DeskChord
import java.awt.event.KeyEvent

/**
 * The window's shortcuts, written once for the keys, the menu bar, the tooltips and what is shown while the command key
 * is held. A terminal has the keyboard most of the time, so off a Mac a letter takes Shift as well: Ctrl with a letter
 * alone is the shell's.
 */
object HomeChords {
    val NewTerminal = letter(Key.T)
    val NewAgent = letter(Key.N)
    val OpenProject = letter(Key.O)
    val CloseTab = letter(Key.W)
    val CloseWindow = letter(Key.W, isShift = true)
    val ClosedTabs = letter(Key.T, isShift = true)
    val Rename = letter(Key.R)
    val Done = letter(Key.Enter)
    val Later = letter(Key.L)
    val SideBySide = letter(Key.D)

    /** The last reply in the terminal's place, to comment on its lines; and all the comments sent. */
    val Reply = letter(Key.E)
    val SendComments = letter(Key.Enter, isShift = true)
    val Stats = letter(Key.B)
    val Find = letter(Key.F, isShift = true)
    val Trees = letter(Key.G, isShift = true)
    val Otto = DeskChord(Key.Zero)
    val Settings = DeskChord(Key.Comma)
    val Minimise = letter(Key.M)
    val Back = letter(Key.LeftBracket)
    val Forward = letter(Key.RightBracket)
    val TextBigger = DeskChord(Key.Equals)
    val TextSmaller = DeskChord(Key.Minus)

    /** ⌘0 is Otto's. */
    val TextActual = DeskChord(Key.Zero, isAlt = true)
    val NextTab = tabStep(Key.DirectionRight)
    val PreviousTab = tabStep(Key.DirectionLeft)
    private val digits = listOf(Key.One, Key.Two, Key.Three, Key.Four, Key.Five, Key.Six, Key.Seven, Key.Eight, Key.Nine)

    /** ⌘1 to ⌘9: the first rows of the left column, as they stand. */
    val Rows = digits.map { DeskChord(it) }

    /** ⌃1 to ⌃9: the terminals of the project shown. */
    val Tabs = digits.map { DeskChord(it, isControl = true) }

    private fun letter(
        key: Key,
        isShift: Boolean = false,
    ): DeskChord {
        return if (HostOs.current == HostOs.MacOs) {
            DeskChord(key, isShift = isShift)
        } else {
            DeskChord(key, isShift = true, isAlt = isShift)
        }
    }

    private fun tabStep(key: Key): DeskChord {
        val isMac = HostOs.current == HostOs.MacOs
        return DeskChord(key, isShift = !isMac, isAlt = isMac)
    }
}

/** [words] with this chord after them, as a tooltip says a key. */
fun DeskChord.after(words: String): String = "$words  ${label()}"

/**
 * Whether [event], read before any component hears it, presses this: the whole chord, nothing more held. The Azeri
 * layout has other letters where others have W, [ and ], and these are on none of its keys. Plus is = with or without
 * Shift, and the number pad's plus and minus are as good.
 */
fun DeskChord.isPressedBy(
    event: KeyEvent,
    os: HostOs = HostOs.current,
): Boolean {
    val isMac = os == HostOs.MacOs
    val isCommand = !isControl
    val isHeld = if (isMac) {
        event.isMetaDown == isCommand && event.isControlDown == isControl && event.isAltDown == isAlt
    } else {
        event.isControlDown == isCommand && event.isAltDown == (isAlt || isControl) && !event.isMetaDown
    }
    val code = key.nativeKeyCode
    val isKey = event.keyCode == code || event.keyCode in SAME_KEYS[code].orEmpty() || event.extendedKeyCode == AZERI_KEYS[code]
    return isHeld && isKey && (event.isShiftDown == isShift || code == KeyEvent.VK_EQUALS)
}

private val AZERI_KEYS = mapOf(
    KeyEvent.VK_W to 'ü',
    KeyEvent.VK_OPEN_BRACKET to 'ö',
    KeyEvent.VK_CLOSE_BRACKET to 'ğ',
).mapValues { (_, letter) -> KeyEvent.getExtendedKeyCodeForChar(letter.code) }

private val SAME_KEYS = mapOf(
    KeyEvent.VK_EQUALS to setOf(KeyEvent.VK_PLUS, KeyEvent.VK_ADD),
    KeyEvent.VK_MINUS to setOf(KeyEvent.VK_SUBTRACT),
)
