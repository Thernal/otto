package io.thernal.otto.features.settings.impl.presentation.view.settings.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import otto.features.settings.impl.generated.resources.Res
import otto.features.settings.impl.generated.resources.settings_appearance
import otto.features.settings.impl.generated.resources.settings_colour
import otto.features.settings.impl.generated.resources.settings_colour_blue
import otto.features.settings.impl.generated.resources.settings_colour_custom
import otto.features.settings.impl.generated.resources.settings_colour_green
import otto.features.settings.impl.generated.resources.settings_colour_hue
import otto.features.settings.impl.generated.resources.settings_colour_orange
import otto.features.settings.impl.generated.resources.settings_colour_pink
import otto.features.settings.impl.generated.resources.settings_colour_red
import otto.features.settings.impl.generated.resources.settings_colour_teal
import otto.features.settings.impl.generated.resources.settings_colour_violet
import otto.features.settings.impl.generated.resources.settings_colour_yellow
import otto.features.settings.impl.generated.resources.settings_theme
import otto.features.settings.impl.generated.resources.settings_theme_dark
import otto.features.settings.impl.generated.resources.settings_theme_light
import otto.features.settings.impl.generated.resources.settings_theme_system
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Palette
import com.composables.icons.lucide.SunMoon
import io.thernal.otto.core.designsystem.components.buttongroup.DsButtonGroup
import io.thernal.otto.core.designsystem.components.colourswatches.DsColourSwatches
import io.thernal.otto.core.designsystem.components.hueslider.DsHueSlider
import io.thernal.otto.core.designsystem.components.sectionheader.DsSectionHeader
import io.thernal.otto.core.designsystem.components.settingrow.DsSettingRow
import io.thernal.otto.core.designsystem.foundation.color.DsAccents
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import io.thernal.otto.core.storage.api.data.ThemeMode
import io.thernal.otto.core.storage.api.data.ThemeSettings
import org.jetbrains.compose.resources.stringResource

/** The theme as a connected button group, and the accent as eight swatches and a free hue. */
@Composable
internal fun AppearanceSection(
    theme: ThemeSettings,
    isHueOpen: Boolean,
    onMode: (ThemeMode) -> Unit,
    onAccent: (Int) -> Unit,
    onHue: (Int) -> Unit,
    onCustom: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val space = DsTheme.space
    val names = mapOf(
        "yellow" to stringResource(Res.string.settings_colour_yellow),
        "orange" to stringResource(Res.string.settings_colour_orange),
        "red" to stringResource(Res.string.settings_colour_red),
        "pink" to stringResource(Res.string.settings_colour_pink),
        "violet" to stringResource(Res.string.settings_colour_violet),
        "blue" to stringResource(Res.string.settings_colour_blue),
        "teal" to stringResource(Res.string.settings_colour_teal),
        "green" to stringResource(Res.string.settings_colour_green),
    )

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(space.space4)) {
        DsSectionHeader(title = stringResource(Res.string.settings_appearance))
        DsSettingRow(icon = Lucide.SunMoon, title = stringResource(Res.string.settings_theme))
        val modes = listOf(ThemeMode.System, ThemeMode.Light, ThemeMode.Dark)
        DsButtonGroup(
            labels = listOf(
                stringResource(Res.string.settings_theme_system),
                stringResource(Res.string.settings_theme_light),
                stringResource(Res.string.settings_theme_dark),
            ),
            selected = modes.indexOf(theme.mode),
            onSelect = { index -> onMode(modes[index]) },
        )
        DsSettingRow(
            icon = Lucide.Palette,
            title = stringResource(Res.string.settings_colour),
            modifier = Modifier.padding(top = space.space8),
        )
        DsColourSwatches(
            hue = theme.accentHue,
            onSelect = onAccent,
            onCustom = onCustom,
            names = names,
            customName = stringResource(Res.string.settings_colour_custom),
        )
        if (isHueOpen || AccentHues.none { hue -> hue == theme.accentHue }) {
            DsHueSlider(
                hue = theme.accentHue,
                onChange = onHue,
                label = stringResource(Res.string.settings_colour_hue),
            )
        }
    }
}

private val AccentHues: List<Int> = DsAccents.map { accent -> accent.hue }

@DsPreview
@Composable
private fun Preview() {
    AppearanceSection(
        theme = ThemeSettings(mode = ThemeMode.Dark, accentHue = 123),
        isHueOpen = false,
        onMode = {},
        onAccent = {},
        onHue = {},
        onCustom = {},
    )
}
