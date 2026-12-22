package io.thernal.otto.features.sessions.impl.presentation.view.newagent.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.model.NewAgentNews
import kotlinx.collections.immutable.ImmutableList

/** Otto's word on this start; the first one is open. */
@Composable
internal fun NewAgentThread(
    state: State<ImmutableList<NewAgentNews>>,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = DsTheme.space.gutter, vertical = DsTheme.space.space12),
        verticalArrangement = Arrangement.spacedBy(DsTheme.space.space12),
    ) {
        state.value.forEach { news -> NewAgentSay(news = news, onRetry = onRetry) }
    }
}
