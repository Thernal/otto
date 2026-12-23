package io.thernal.otto.features.settings.impl.presentation.view.settings.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Moon
import com.composables.icons.lucide.Sun
import com.composables.icons.lucide.SunMoon
import io.thernal.otto.core.designsystem.components.ot.OtHeading
import io.thernal.otto.core.designsystem.components.ot.OtSegment
import io.thernal.otto.core.designsystem.components.ot.OtSegments
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.storage.api.data.ThemeMode
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import otto.features.settings.impl.generated.resources.Res
import otto.features.settings.impl.generated.resources.settings_appearance
import otto.features.settings.impl.generated.resources.settings_theme_dark
import otto.features.settings.impl.generated.resources.settings_theme_light
import otto.features.settings.impl.generated.resources.settings_theme_system

/** Light, dark, or as the phone is, side by side. */
@Composable
internal fun AppearanceSection(
    mode: ThemeMode,
    onMode: (ThemeMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val modes = ThemeMode.entries
    Column(modifier = modifier) {
        OtHeading(
            text = stringResource(Res.string.settings_appearance),
            modifier = Modifier.padding(start = OtSpace.s12, end = OtSpace.s12, bottom = OtSpace.s8),
        )
        OtSegments(
            segments = modes.map { choice ->
                OtSegment(
                    label = stringResource(choice.toLabel()),
                    icon = choice.toIcon(),
                )
            },
            selected = modes.indexOf(mode),
            onSelect = { index -> onMode(modes[index]) },
        )
    }
}

private fun ThemeMode.toLabel(): StringResource {
    return when (this) {
        ThemeMode.System -> Res.string.settings_theme_system
        ThemeMode.Light -> Res.string.settings_theme_light
        ThemeMode.Dark -> Res.string.settings_theme_dark
    }
}

private fun ThemeMode.toIcon(): ImageVector {
    return when (this) {
        ThemeMode.System -> Lucide.SunMoon
        ThemeMode.Light -> Lucide.Sun
        ThemeMode.Dark -> Lucide.Moon
    }
}

@DsPreview
@Composable
private fun Preview() {
    AppearanceSection(mode = ThemeMode.Dark, onMode = {})
}
