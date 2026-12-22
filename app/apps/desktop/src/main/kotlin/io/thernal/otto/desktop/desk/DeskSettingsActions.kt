package io.thernal.otto.desktop.desk

import io.thernal.otto.core.daemon.PairEvent
import io.thernal.otto.desktop.Outcome
import io.thernal.otto.desktop.settings.ThemeChoice
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

/** What Settings asks of the app: a choice kept, or a device changed through the daemon (how it ended is the result). */
data class DeskSettingsActions(
    val onTheme: (ThemeChoice) -> Unit = {},
    val onAccent: (Int) -> Unit = {},
    val onMicrophone: (String) -> Unit = {},
    val onSpeaker: (String) -> Unit = {},
    val onLanguage: (String) -> Unit = {},
    val onVoice: (String) -> Unit = {},
    val onRename: suspend (DeskDevice, String) -> Outcome = { _, _ -> Outcome.Done },
    val onRemove: suspend (DeskDevice) -> Outcome = { Outcome.Done },
    /** Opens a pairing for a phone to claim. */
    val onPair: () -> Flow<PairEvent> = { emptyFlow() },
)
