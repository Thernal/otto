package io.thernal.otto.desktop.desk

import androidx.compose.ui.input.key.Key

/** The column's shortcuts, written once for the registry and for the rows that show them. */
internal object DeskChords {
    val Otto = DeskChord(Key.One)
    val Needs = DeskChord(Key.J)
    val NewAgent = DeskChord(Key.N)
    val NewAgentHere = DeskChord(Key.N, isShift = true)
    val Clear = DeskChord(Key.K, isShift = true)
    val Close = DeskChord(Key.W)
    val Stop = DeskChord(Key.Period)
    val Info = DeskChord(Key.I)
    val Load = DeskChord(Key.L)
    val Archive = DeskChord(Key.F, isShift = true)
    val Settings = DeskChord(Key.Comma)

    /** ⌘2 to ⌘9: the agents in list order. */
    val Agents = listOf(Key.Two, Key.Three, Key.Four, Key.Five, Key.Six, Key.Seven, Key.Eight, Key.Nine)
        .map { DeskChord(it) }
}
