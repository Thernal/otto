package io.thernal.otto.core.designsystem.foundation.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewWrapperProvider

class ThemeWrapper : PreviewWrapperProvider {
    @Composable
    override fun Wrap(content: @Composable () -> Unit) {
        DsThemeProvider {
            Box(
                modifier = Modifier
                    .background(DsTheme.colors.background01)
                    .padding(DsTheme.space.space16),
            ) {
                content()
            }
        }
    }
}
