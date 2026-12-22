package io.thernal.otto.core.designsystem.components.zone

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import com.composables.icons.lucide.Hand
import com.composables.icons.lucide.Lucide
import io.thernal.otto.core.designsystem.components.state.DsState
import io.thernal.otto.core.designsystem.components.state.DsStateGlyph
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * What a [DsZone]'s body says when nothing is in it: a [glyph] beside a line, centred, filling the body. A [caption]
 * after it names the next step, in the quiet ink, on the same line: it gives way with an ellipsis, the row never grows.
 */
@Composable
fun DsZoneEmpty(
    glyph: DsState,
    text: String,
    modifier: Modifier = Modifier,
    caption: String? = null,
) {
    val headline = if (caption != null) {
        DsTheme.colors.content01
    } else {
        DsTheme.colors.content02
    }
    Row(
        modifier = modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(
            space = DsTheme.space.space8,
            alignment = Alignment.CenterHorizontally,
        ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DsStateGlyph(state = glyph, contentDescription = null)
        DsText(
            text = text,
            style = DsTheme.typography.label,
            color = headline,
            maxLines = 1,
        )
        if (caption != null) {
            DsText(
                text = caption,
                modifier = Modifier.weight(weight = 1f, fill = false),
                style = DsTheme.typography.caption,
                color = DsTheme.colors.content02,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@DsPreview
@Composable
private fun Preview() {
    DsZone(icon = Lucide.Hand, title = "Needs you", count = 0, bodyHeight = DsTheme.frame.zoneNeeds) {
        DsZoneEmpty(glyph = DsState.Done, text = "Nothing waits")
    }
}
