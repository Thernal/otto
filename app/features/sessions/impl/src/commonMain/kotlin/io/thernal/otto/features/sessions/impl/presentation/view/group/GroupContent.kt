package io.thernal.otto.features.sessions.impl.presentation.view.group

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import io.thernal.otto.core.designsystem.components.ot.OtAppBar
import io.thernal.otto.core.designsystem.components.ot.OtIconButton
import io.thernal.otto.core.designsystem.components.ot.OtTab
import io.thernal.otto.core.designsystem.components.ot.OtTabs
import io.thernal.otto.core.designsystem.components.ot.otBottomRule
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.features.sessions.impl.presentation.view.group.components.GroupElsewhere
import io.thernal.otto.features.sessions.impl.presentation.view.group.components.GroupTerminal
import io.thernal.otto.features.sessions.impl.presentation.view.group.contract.GroupCallbacks
import io.thernal.otto.features.sessions.impl.presentation.view.group.contract.GroupIntent
import io.thernal.otto.features.sessions.impl.presentation.view.group.contract.GroupState
import org.jetbrains.compose.resources.stringResource
import otto.features.sessions.impl.generated.resources.Res
import otto.features.sessions.impl.generated.resources.group_new_agent

/** The project's agents as tabs over the shown one's terminal. */
@Composable
internal fun GroupContent(
    state: State<GroupState>,
    onIntent: (GroupIntent) -> Unit,
    callbacks: GroupCallbacks,
    modifier: Modifier = Modifier,
) {
    val group = state.value
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(OtTheme.colors.background01)
            .navigationBarsPadding()
            .imePadding(),
    ) {
        OtAppBar(title = group.title, onBack = callbacks.onBack) {
            OtIconButton(
                icon = Lucide.Plus,
                label = stringResource(Res.string.group_new_agent),
                onClick = { callbacks.onNewAgent(group.folder) },
            )
        }
        OtTabs(
            tabs = group.tabs.map { tab -> OtTab(key = tab.sessionId, title = tab.title, state = tab.state) },
            selected = group.selected,
            onSelect = { sessionId -> onIntent(GroupIntent.Select(sessionId = sessionId)) },
            modifier = Modifier.fillMaxWidth().otBottomRule(OtTheme.colors.border01),
        )
        if (group.hasTerminal) {
            GroupTerminal(group = group, onIntent = onIntent, modifier = Modifier.weight(1f))
        } else {
            GroupElsewhere(
                onChat = { group.selected?.let(callbacks.onChat) },
                modifier = Modifier.weight(1f).fillMaxWidth(),
            )
        }
    }
}

@DsPreview
@Composable
private fun Preview() {
    GroupContent(
        state = rememberUpdatedState(GroupState(title = "Otto")),
        onIntent = {},
        callbacks = GroupCallbacks(onBack = {}, onChat = {}, onNewAgent = {}),
    )
}
