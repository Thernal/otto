package io.thernal.otto.core.designsystem.components.text

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp

/** The width of [count] characters of [style]: as many advances of "0" as it is long, measured in its own font. */
@Composable
fun rememberChWidth(
    style: TextStyle,
    count: Int,
): Dp {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current

    return remember(measurer, style, count, density) {
        with(density) {
            (measurer.measure(text = "0", style = style).size.width * count).toDp()
        }
    }
}
