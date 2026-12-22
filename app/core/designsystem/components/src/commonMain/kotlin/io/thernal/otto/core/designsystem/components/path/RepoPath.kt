package io.thernal.otto.core.designsystem.components.path

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/** A path from ~ on one line, cut at its start: its end is what tells one from another. */
@Composable
internal fun RepoPath(
    path: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val inked = style.copy(fontFamily = DsTheme.typography.fonts.mono, color = color)
    val measurer = rememberTextMeasurer()

    // Measured by hand: Skia (desktop, iOS) draws TextOverflow.StartEllipsis as a cut at the end.
    BoxWithConstraints(modifier = modifier.clearAndSetSemantics { contentDescription = path }) {
        val room = constraints.maxWidth
        val shown = remember(path, inked, room, measurer) {
            cutAtStart(path = path) { text ->
                measurer.measure(text = text, style = inked, softWrap = false, maxLines = 1).size.width <= room
            }
        }
        BasicText(text = shown, style = inked, maxLines = 1, softWrap = false)
    }
}
