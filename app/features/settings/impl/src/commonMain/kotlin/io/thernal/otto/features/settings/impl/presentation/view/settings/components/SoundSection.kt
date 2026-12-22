package io.thernal.otto.features.settings.impl.presentation.view.settings.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import otto.features.settings.impl.generated.resources.Res
import otto.features.settings.impl.generated.resources.settings_language_az
import otto.features.settings.impl.generated.resources.settings_language_en
import otto.features.settings.impl.generated.resources.settings_language_ru
import otto.features.settings.impl.generated.resources.settings_language_tr
import otto.features.settings.impl.generated.resources.settings_sound
import otto.features.settings.impl.generated.resources.settings_sound_input
import otto.features.settings.impl.generated.resources.settings_sound_input_dictation
import otto.features.settings.impl.generated.resources.settings_sound_input_recording
import otto.features.settings.impl.generated.resources.settings_sound_language
import otto.features.settings.impl.generated.resources.settings_sound_voice
import otto.features.settings.impl.generated.resources.settings_voice_babek
import otto.features.settings.impl.generated.resources.settings_voice_banu
import otto.features.settings.impl.generated.resources.settings_voice_default
import com.composables.icons.lucide.Languages
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Mic
import com.composables.icons.lucide.Volume2
import io.thernal.otto.core.designsystem.components.buttongroup.DsButtonGroup
import io.thernal.otto.core.designsystem.components.menu.DsMenuItem
import io.thernal.otto.core.designsystem.components.sectionheader.DsSectionHeader
import io.thernal.otto.core.designsystem.components.settingrow.DsSettingRow
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import io.thernal.otto.core.designsystem.overlay.api.domain.placement.OverlayPlacement
import io.thernal.otto.core.designsystem.overlay.api.presentation.dropdown.OverlayDropdown
import io.thernal.otto.core.storage.api.data.SoundInput
import io.thernal.otto.core.storage.api.data.SoundSettings
import io.thernal.otto.features.settings.impl.presentation.view.settings.model.Languages
import io.thernal.otto.features.settings.impl.presentation.view.settings.model.Voices
import org.jetbrains.compose.resources.stringResource

/** Sound in — written down here or recorded and written down on a computer, in a language — and sound out, a voice. */
@Composable
internal fun SoundSection(
    sound: SoundSettings,
    onInput: (SoundInput) -> Unit,
    onLanguage: (String) -> Unit,
    onVoice: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val space = DsTheme.space

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(space.space4)) {
        DsSectionHeader(title = stringResource(Res.string.settings_sound))
        DsSettingRow(icon = Lucide.Mic, title = stringResource(Res.string.settings_sound_input))
        val inputs = listOf(SoundInput.Dictation, SoundInput.Recording)
        DsButtonGroup(
            labels = listOf(
                stringResource(Res.string.settings_sound_input_dictation),
                stringResource(Res.string.settings_sound_input_recording),
            ),
            selected = inputs.indexOf(sound.input),
            onSelect = { index -> onInput(inputs[index]) },
        )
        Choice(
            icon = Lucide.Languages,
            title = stringResource(Res.string.settings_sound_language),
            options = Languages,
            selected = sound.language,
            label = { tag -> languageName(tag) },
            onSelect = onLanguage,
            modifier = Modifier.padding(top = space.space8),
        )
        Choice(
            icon = Lucide.Volume2,
            title = stringResource(Res.string.settings_sound_voice),
            options = Voices,
            selected = sound.voice,
            label = { voice -> voiceName(voice) },
            onSelect = onVoice,
        )
    }
}

/** A row whose value is picked from a menu that opens under it. */
@Composable
private fun Choice(
    icon: ImageVector,
    title: String,
    options: List<String>,
    selected: String,
    label: @Composable (String) -> String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var isOpen by remember { mutableStateOf(false) }

    OverlayDropdown(
        isExpanded = isOpen,
        onExpandedChange = { isExpanded -> isOpen = isExpanded },
        menuContent = {
            Column(modifier = Modifier.width(IntrinsicSize.Max).padding(vertical = DsTheme.space.space4)) {
                options.forEach { option ->
                    DsMenuItem(
                        text = label(option),
                        icon = icon,
                        onClick = {
                            isOpen = false
                            onSelect(option)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        modifier = modifier.fillMaxWidth(),
        placement = OverlayPlacement.BottomEnd,
        isWidthMatchingAnchor = false,
        isToggledByAnchor = false,
    ) {
        DsSettingRow(icon = icon, title = title, value = label(selected), onClick = { isOpen = !isOpen })
    }
}

@Composable
private fun languageName(tag: String): String {
    return when (tag.substringBefore('-')) {
        "az" -> stringResource(Res.string.settings_language_az)
        "en" -> stringResource(Res.string.settings_language_en)
        "tr" -> stringResource(Res.string.settings_language_tr)
        "ru" -> stringResource(Res.string.settings_language_ru)
        else -> tag
    }
}

@Composable
private fun voiceName(voice: String): String {
    return when (voice) {
        "" -> stringResource(Res.string.settings_voice_default)
        "az-AZ-BabekNeural" -> stringResource(Res.string.settings_voice_babek)
        "az-AZ-BanuNeural" -> stringResource(Res.string.settings_voice_banu)
        else -> voice
    }
}

@DsPreview
@Composable
private fun Preview() {
    SoundSection(sound = SoundSettings(), onInput = {}, onLanguage = {}, onVoice = {})
}
