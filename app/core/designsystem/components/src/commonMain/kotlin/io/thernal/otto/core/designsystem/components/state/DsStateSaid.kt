package io.thernal.otto.core.designsystem.components.state

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * An agent's [state] said: its mark and its [word], in the state's colour — the start of an agent's second line in a
 * list, and of its chat's head. The word is always written; the mark never stands alone.
 */
@Composable
fun DsStateSaid(
    state: DsAgentState,
    word: String,
    modifier: Modifier = Modifier,
    style: TextStyle = DsTheme.typography.label,
) {
    val tone = state.tone()
    val icon = state.icon
    val mark = DsTheme.size.iconSign

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space4),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon == null) {
            StateSpin(color = tone.mark, size = mark)
        } else {
            DsIcon(icon = icon, contentDescription = null, size = mark, tint = tone.mark)
        }
        DsText(
            text = word,
            style = style.copy(fontWeight = DsTheme.typography.weights.medium),
            color = tone.word,
            maxLines = 1,
        )
    }
}

@DsPreview
@Composable
private fun Preview() {
    Column(verticalArrangement = Arrangement.spacedBy(DsTheme.space.space8)) {
        DsAgentState.entries.forEach { state -> DsStateSaid(state = state, word = state.name) }
    }
}
