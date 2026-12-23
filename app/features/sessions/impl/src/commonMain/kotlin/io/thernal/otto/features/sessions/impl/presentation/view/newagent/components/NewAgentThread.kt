package io.thernal.otto.features.sessions.impl.presentation.view.newagent.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import io.thernal.otto.core.designsystem.components.ot.OtGroup
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.model.NewAgentNews
import kotlinx.collections.immutable.ImmutableList

/** What the computer says about this start; nothing while all is as the rows show. */
@Composable
internal fun NewAgentThread(
    state: State<ImmutableList<NewAgentNews>>,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (state.value.isEmpty()) {
        return
    }
    OtGroup(modifier = modifier) {
        state.value.forEachIndexed { index, news ->
            NewAgentSay(news = news, isFirst = index == 0, onRetry = onRetry)
        }
    }
}
