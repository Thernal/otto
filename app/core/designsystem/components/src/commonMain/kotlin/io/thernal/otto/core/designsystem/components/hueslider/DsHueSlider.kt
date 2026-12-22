package io.thernal.otto.core.designsystem.components.hueslider

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.thernal.otto.core.designsystem.foundation.color.oklch
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview

/**
 * Any hue, 0..359: Material's slider over a track that shows every hue in turn, its thumb in the hue chosen.
 * [label] is what it is called aloud.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DsHueSlider(
    hue: Int,
    onChange: (Int) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
) {
    val rainbow = remember {
        Brush.horizontalGradient(colors = (0..HUE_STOPS).map { stop -> hueColor(stop * FULL_TURN / HUE_STOPS) })
    }

    Slider(
        value = hue.toFloat(),
        onValueChange = { value -> onChange(value.toInt().coerceIn(0, MAX_HUE)) },
        modifier = modifier.fillMaxWidth().semantics { contentDescription = label },
        valueRange = 0f..MAX_HUE.toFloat(),
        track = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(TRACK_HEIGHT)
                    .background(brush = rainbow, shape = CircleShape),
            )
        },
        thumb = {
            SliderDefaults.Thumb(
                interactionSource = remember { MutableInteractionSource() },
                colors = SliderDefaults.colors(thumbColor = hueColor(hue)),
            )
        },
    )
}

private fun hueColor(hue: Int): Color {
    return oklch(lightness = LIGHTNESS, chroma = CHROMA, hue = hue)
}

private val TRACK_HEIGHT = 16.dp
private const val MAX_HUE = 359
private const val FULL_TURN = 360
private const val HUE_STOPS = 12
private const val LIGHTNESS = 0.78
private const val CHROMA = 0.15

@DsPreview
@Composable
private fun Preview() {
    DsHueSlider(hue = 96, onChange = {}, label = "Hue")
}
