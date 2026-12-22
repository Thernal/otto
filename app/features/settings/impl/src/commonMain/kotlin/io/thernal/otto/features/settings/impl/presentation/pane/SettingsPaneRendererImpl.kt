package io.thernal.otto.features.settings.impl.presentation.pane

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.thernal.otto.features.settings.api.presentation.pane.SettingsPaneRenderer
import io.thernal.otto.features.settings.impl.presentation.view.settings.SettingsView

class SettingsPaneRendererImpl : SettingsPaneRenderer {
    @Composable
    override fun Render(modifier: Modifier) {
        Box(modifier = modifier) {
            SettingsView()
        }
    }
}
