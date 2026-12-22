package io.thernal.otto.features.settings.api.presentation.pane

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier

/**
 * Draws Settings — the theme and its colour, sound in and out, the owner's devices — as a tab of another feature's
 * layout, with its own state: what it opens goes on the navigator the pane is given as `LocalNavigator`.
 */
interface SettingsPaneRenderer {
    @Composable
    fun Render(modifier: Modifier)
}

val LocalSettingsPaneRenderer = compositionLocalOf<SettingsPaneRenderer> { PreviewSettingsPaneRenderer }

/** Draws nothing, so a preview of the layout around the pane composes without the feature installed. */
private object PreviewSettingsPaneRenderer : SettingsPaneRenderer {
    @Composable
    override fun Render(modifier: Modifier) {
        // Intentionally empty: a preview renders the layout, not the pane inside it.
    }
}

@Composable
fun SettingsPane(modifier: Modifier = Modifier) {
    LocalSettingsPaneRenderer.current.Render(modifier = modifier)
}
