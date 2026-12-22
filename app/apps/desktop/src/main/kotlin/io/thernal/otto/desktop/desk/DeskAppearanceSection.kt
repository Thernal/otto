package io.thernal.otto.desktop.desk

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Palette
import com.composables.icons.lucide.SunMoon
import io.thernal.otto.core.designsystem.components.buttongroup.DsButtonGroup
import io.thernal.otto.core.designsystem.components.colourswatches.DsColourSwatches
import io.thernal.otto.core.designsystem.components.hueslider.DsHueSlider
import io.thernal.otto.core.designsystem.components.sectionheader.DsSectionHeader
import io.thernal.otto.core.designsystem.components.settingrow.DsSettingRow
import io.thernal.otto.core.designsystem.foundation.color.DsAccents
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import io.thernal.otto.desktop.settings.DeskSettings
import io.thernal.otto.desktop.settings.ThemeChoice

/** The theme as a connected button group, and the colour as eight swatches and a free hue. */
@Composable
internal fun DeskAppearanceSection(
    settings: DeskSettings,
    actions: DeskSettingsActions,
    modifier: Modifier = Modifier,
) {
    var isHueOpen by remember { mutableStateOf(false) }
    val isCustom = DsAccents.none { it.hue == settings.accentHue }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(DsTheme.space.space4)) {
        DsSectionHeader(title = "Appearance")
        DsSettingRow(icon = Lucide.SunMoon, title = "Theme")
        DsButtonGroup(
            labels = ThemeChoice.entries.map { it.name },
            selected = ThemeChoice.entries.indexOf(settings.theme),
            onSelect = { index -> actions.onTheme(ThemeChoice.entries[index]) },
        )
        DsSettingRow(icon = Lucide.Palette, title = "Colour", modifier = Modifier.padding(top = DsTheme.space.space8))
        DsColourSwatches(
            hue = settings.accentHue,
            onSelect = { hue ->
                isHueOpen = false
                actions.onAccent(hue)
            },
            onCustom = { isHueOpen = true },
            names = DsAccents.associate { it.name to it.name.replaceFirstChar(Char::uppercase) },
            customName = "Custom",
        )
        if (isHueOpen || isCustom) {
            DsHueSlider(hue = settings.accentHue, onChange = actions.onAccent, label = "Hue")
        }
    }
}
