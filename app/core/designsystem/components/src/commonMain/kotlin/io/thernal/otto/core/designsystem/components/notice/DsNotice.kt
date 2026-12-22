package io.thernal.otto.core.designsystem.components.notice

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import io.thernal.otto.core.designsystem.components.button.DsButton
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis
import io.thernal.otto.core.designsystem.components.button.DsButtonSize
import io.thernal.otto.core.designsystem.components.button.emphasis.quiet
import io.thernal.otto.core.designsystem.components.button.size.small
import io.thernal.otto.core.designsystem.components.state.DsState
import io.thernal.otto.core.designsystem.components.state.DsStateGlyph
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsAccentsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * News from the background as a plain line under a head: a [state]'s glyph, one line of [text] and a way there. A
 * screen reader says it as it arrives.
 */
@Composable
fun DsNotice(
    text: String,
    actionLabel: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    state: DsState = DsState.Done,
) {
    val space = DsTheme.space
    val rule = DsTheme.borderWidth.hairline
    val ruleColor = DsTheme.colors.border01

    Row(
        modifier = modifier
            .fillMaxWidth()
            .drawBehind {
                val y = size.height - rule.toPx() / 2
                drawLine(
                    color = ruleColor,
                    start = Offset(x = 0f, y = y),
                    end = Offset(x = size.width, y = y),
                    strokeWidth = rule.toPx(),
                )
            }
            .defaultMinSize(minHeight = DsTheme.size.targetMin)
            .semantics { liveRegion = LiveRegionMode.Polite }
            .padding(start = space.gutter, end = space.space4),
        horizontalArrangement = Arrangement.spacedBy(space.space8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DsStateGlyph(state = state, contentDescription = null, size = DsTheme.frame.glyphSmall)
        DsText(
            text = text,
            modifier = Modifier.weight(1f),
            style = DsTheme.typography.label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        DsButton(onClick = onAction, emphasis = DsButtonEmphasis.quiet, size = DsButtonSize.small) {
            DsText(text = actionLabel)
        }
    }
}

@DsAccentsPreview
@Composable
private fun Preview() {
    DsNotice(text = "Otto opened an agent in Recipes", actionLabel = "Open", onAction = {})
}
