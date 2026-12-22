package io.thernal.otto.core.designsystem.components.loadrow

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MessageSquare
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.components.state.DsState
import io.thernal.otto.core.designsystem.components.state.DsStateGlyph
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * One line of the load view: the [state]'s glyph ([stateLabel] for a screen reader), the [name] over its [detail],
 * a mark when the agent reported its load itself ([reportedLabel]) and its [points], with a rule under it unless it
 * is the last. [inset] is the padding at both sides.
 */
@Composable
fun DsLoadRow(
    state: DsState,
    stateLabel: String,
    name: String,
    detail: String,
    modifier: Modifier = Modifier,
    points: Int? = null,
    reportedLabel: String? = null,
    hasRule: Boolean = true,
    inset: Dp = DsTheme.space.gutter,
) {
    val colors = DsTheme.colors
    val typography = DsTheme.typography
    val space = DsTheme.space
    val rule = DsTheme.borderWidth.hairline

    Row(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {}
            .drawBehind {
                if (hasRule) {
                    val y = size.height - rule.toPx() / 2
                    drawLine(
                        color = colors.border01,
                        start = Offset(x = inset.toPx(), y = y),
                        end = Offset(x = size.width - inset.toPx(), y = y),
                        strokeWidth = rule.toPx(),
                    )
                }
            }
            .defaultMinSize(minHeight = DsTheme.size.targetMin)
            .padding(horizontal = inset, vertical = space.space4),
        horizontalArrangement = Arrangement.spacedBy(space.space10),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DsStateGlyph(state = state, contentDescription = stateLabel, size = DsTheme.frame.glyphSmall)
        Column(modifier = Modifier.weight(1f)) {
            DsText(text = name, style = typography.label)
            if (detail.isNotEmpty()) {
                DsText(text = detail, style = typography.caption, color = colors.content02)
            }
        }
        if (reportedLabel != null) {
            DsIcon(
                icon = Lucide.MessageSquare,
                contentDescription = reportedLabel,
                size = DsTheme.size.iconSm,
                tint = colors.content02,
            )
        }
        if (points != null) {
            DsText(text = points.toString(), style = typography.heading)
        }
    }
}

@DsPreview
@Composable
private fun Preview() {
    Column {
        DsLoadRow(
            state = DsState.Working,
            stateLabel = "Working",
            name = "Deep link routes",
            detail = "Otto · app · Gradle tests",
            points = 3,
            reportedLabel = "Reported by the agent",
        )
        DsLoadRow(
            state = DsState.Queued,
            stateLabel = "Queued",
            name = "Desktop routes",
            detail = "for Notification taps · at ≤ 5",
            hasRule = false,
        )
    }
}
