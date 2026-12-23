package io.thernal.otto.features.settings.impl.presentation.view.settings.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import io.thernal.otto.core.designsystem.components.ot.OtHeading
import io.thernal.otto.core.designsystem.components.ot.OtIcon
import io.thernal.otto.core.designsystem.components.ot.OtRow
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.storage.api.data.ThemeMode
import io.thernal.otto.features.settings.impl.presentation.view.settings.components.AppearanceSection
import org.jetbrains.compose.resources.stringResource
import otto.features.settings.impl.generated.resources.Res
import otto.features.settings.impl.generated.resources.settings_appearance
import otto.features.settings.impl.generated.resources.settings_theme_dark
import otto.features.settings.impl.generated.resources.settings_theme_light
import otto.features.settings.impl.generated.resources.settings_theme_system

/** Light, dark, or as the phone is. */
@Composable
internal fun AppearanceSection(
    mode: ThemeMode,
    onMode: (ThemeMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        OtHeading(
            text = stringResource(Res.string.settings_appearance),
            modifier = Modifier.padding(horizontal = OtSpace.s8, vertical = OtSpace.s8),
        )
        ThemeMode.entries.forEach { choice ->
            OtRow(
                title = stringResource(
                    when (choice) {
                        ThemeMode.System -> Res.string.settings_theme_system
                        ThemeMode.Light -> Res.string.settings_theme_light
                        ThemeMode.Dark -> Res.string.settings_theme_dark
                    },
                ),
                onClick = { onMode(choice) },
                end = if (choice == mode) {
                    { OtIcon(icon = Lucide.Check, tint = OtTheme.colors.interactive01) }
                } else {
                    null
                },
                modifier = Modifier.semantics { selected = choice == mode },
            )
        }
    }
}

@DsPreview
@Composable
private fun Preview() {
    AppearanceSection(mode = ThemeMode.Dark, onMode = {})
}
