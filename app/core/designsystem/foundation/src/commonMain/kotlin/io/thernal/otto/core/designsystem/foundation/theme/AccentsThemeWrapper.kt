package io.thernal.otto.core.designsystem.foundation.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewWrapperProvider
import androidx.compose.ui.unit.dp
import io.thernal.otto.core.designsystem.foundation.color.DsAccents

/** The preview under three of the accent swatches, one below another: the default, a blue and a pink. */
class AccentsThemeWrapper : PreviewWrapperProvider {
    @Composable
    override fun Wrap(content: @Composable () -> Unit) {
        Column {
            DsAccents.filter { accent -> accent.name in PREVIEW_ACCENTS }.forEach { accent ->
                DsThemeProvider(accentHue = accent.hue) {
                    Column(
                        modifier = Modifier
                            .width(PHONE_WIDTH)
                            .background(DsTheme.colors.background01)
                            .padding(vertical = DsTheme.space.space16),
                        verticalArrangement = Arrangement.spacedBy(DsTheme.space.space12),
                    ) {
                        content()
                    }
                }
            }
        }
    }
}

private val PHONE_WIDTH = 393.dp
private val PREVIEW_ACCENTS = setOf("yellow", "blue", "pink")
