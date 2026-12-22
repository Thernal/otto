package io.thernal.otto.core.designsystem.components.agentline

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import io.thernal.otto.core.designsystem.components.state.DsState
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/** What waits, in one word, as an amber pill (red for a failure): the agent's own, or a folder's. */
@Composable
internal fun AgentLineTag(
    text: String,
    state: DsState?,
    modifier: Modifier = Modifier,
) {
    val colors = DsTheme.colors
    val typography = DsTheme.typography
    val isFailed = state == DsState.Failed

    DsText(
        text = text,
        modifier = modifier
            .background(
                color = if (isFailed) {
                    colors.dangerBg
                } else {
                    colors.attentionBg
                },
                shape = DsTheme.rounding.radiusPill,
            )
            .padding(horizontal = DsTheme.space.space8, vertical = DsTheme.space.space2),
        style = typography.caption.copy(fontWeight = typography.weights.medium),
        color = if (isFailed) {
            colors.danger
        } else {
            colors.attention
        },
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}
