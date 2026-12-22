package io.thernal.otto.desktop.desk

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.composables.icons.lucide.Languages
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Mic
import com.composables.icons.lucide.Volume2
import io.thernal.otto.core.designsystem.components.sectionheader.DsSectionHeader
import io.thernal.otto.desktop.settings.AudioDevices
import io.thernal.otto.desktop.settings.DeskSettings

/** Sound: the microphone and the language writing down uses; the speaker and the voice that reads aloud. */
@Composable
internal fun DeskSoundSection(
    settings: DeskSettings,
    actions: DeskSettingsActions,
    modifier: Modifier = Modifier,
    microphones: List<String> = remember { AudioDevices.microphones() },
    speakers: List<String> = remember { AudioDevices.speakers() },
) {
    Column(modifier = modifier) {
        DsSectionHeader(title = "Sound")
        DeskChoiceRow(
            icon = Lucide.Mic,
            title = "Microphone",
            options = listOf("" to SYSTEM_DEFAULT) + microphones.map { it to it },
            selected = settings.microphone,
            onSelect = actions.onMicrophone,
        )
        DeskChoiceRow(
            icon = Lucide.Languages,
            title = "Language for writing down",
            options = DeskSettings.LANGUAGES.map { it to it },
            selected = settings.language,
            onSelect = actions.onLanguage,
        )
        DeskChoiceRow(
            icon = Lucide.Volume2,
            title = "Speaker",
            options = listOf("" to SYSTEM_DEFAULT) + speakers.map { it to it },
            selected = settings.speaker,
            onSelect = actions.onSpeaker,
        )
        DeskChoiceRow(
            icon = Lucide.Volume2,
            title = "Voice for reading aloud",
            options = DeskSettings.VOICES.map { it to it.ifEmpty { "This computer's own" } },
            selected = settings.voice,
            onSelect = actions.onVoice,
        )
    }
}

private const val SYSTEM_DEFAULT = "System default"
