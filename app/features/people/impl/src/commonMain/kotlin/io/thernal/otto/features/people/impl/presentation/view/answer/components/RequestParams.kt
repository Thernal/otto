package io.thernal.otto.features.people.impl.presentation.view.answer.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.features.people.impl.presentation.preview.PreviewRequest
import kotlinx.coroutines.flow.map

/** The values of a request: the names in one column, as wide as the widest, each value whole beside its own. */
@Composable
internal fun RequestParams(
    params: Map<String, String>,
    modifier: Modifier = Modifier,
) {
    val colors = OtTheme.colors
    val style = OtTheme.type.code
    Layout(
        content = {
            params.forEach { (name, value) ->
                BasicText(text = name, style = style.copy(color = colors.content05))
                BasicText(text = value, style = style.copy(color = colors.content01))
            }
        },
        modifier = modifier
            .fillMaxWidth()
            .background(color = colors.overlay05, shape = RoundedCornerShape(OtTheme.metrics.radiusSm))
            .padding(horizontal = OtSpace.s12, vertical = OtSpace.s10),
    ) { measurables, constraints ->
        val gap = OtSpace.s16.roundToPx()
        val between = OtSpace.s4.roundToPx()
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        // A long name wraps too: a value keeps at least half of the room.
        val names = measurables.filterIndexed { index, _ -> index % 2 == 0 }
            .map { name -> name.measure(loose.copy(maxWidth = (constraints.maxWidth - gap) / 2)) }
        val start = (names.maxOfOrNull { name -> name.width } ?: 0) + gap
        val values = measurables.filterIndexed { index, _ -> index % 2 == 1 }
            .map { value -> value.measure(loose.copy(maxWidth = constraints.maxWidth - start)) }
        val heights = names.zip(values) { name, value -> maxOf(name.height, value.height) }
        layout(width = constraints.maxWidth, height = heights.sum() + between * (heights.size - 1).coerceAtLeast(0)) {
            var y = 0
            heights.forEachIndexed { index, height ->
                names[index].placeRelative(x = 0, y = y)
                values[index].placeRelative(x = start, y = y)
                y += height + between
            }
        }
    }
}

@DsPreview
@Composable
private fun Preview() {
    RequestParams(params = PreviewRequest.params)
}
