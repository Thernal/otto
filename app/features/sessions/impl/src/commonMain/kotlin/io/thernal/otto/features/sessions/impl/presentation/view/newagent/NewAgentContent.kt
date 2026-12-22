package io.thernal.otto.features.sessions.impl.presentation.view.newagent

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewParameter
import io.thernal.otto.core.designsystem.components.page.DsPage
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.components.NewAgentBar
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.components.NewAgentInput
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.components.NewAgentOptions
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.components.NewAgentPicker
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.components.NewAgentPickerCallbacks
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.components.NewAgentThread
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.contract.NewAgentCallbacks
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.contract.NewAgentIntent
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.contract.NewAgentState
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.mapper.toBarState
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.mapper.toInputState
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.mapper.toNewsState
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.mapper.toOptionsState
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.mapper.toPickerState
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.preview.NewAgentStatePreviewProvider

/** A new agent is a new chat: Otto's word, the options above the input, and the input with Start. */
@Composable
internal fun NewAgentContent(
    state: State<NewAgentState>,
    onIntent: (NewAgentIntent) -> Unit,
    callbacks: NewAgentCallbacks,
    modifier: Modifier = Modifier,
) {
    DsPage(modifier = modifier) {
        Column(modifier = Modifier.fillMaxSize()) {
            NewAgentBar(state = state.toBarState(), onBack = callbacks.onBack)
            NewAgentThread(
                state = state.toNewsState(),
                onRetry = { onIntent(NewAgentIntent.Retry) },
                modifier = Modifier.weight(1f),
            )
            NewAgentPicker(
                state = state.toPickerState(),
                callbacks = NewAgentPickerCallbacks(
                    onChoose = { index -> onIntent(NewAgentIntent.Choose(index)) },
                    onBranch = { name -> onIntent(NewAgentIntent.Branch(name)) },
                    onDismiss = { onIntent(NewAgentIntent.Dismiss) },
                ),
            )
            NewAgentOptions(
                state = state.toOptionsState(),
                onOpen = { option -> onIntent(NewAgentIntent.Open(option)) },
            )
            NewAgentInput(
                state = state.toInputState(),
                onDraft = { text -> onIntent(NewAgentIntent.Draft(text)) },
                onStart = { onIntent(NewAgentIntent.Start) },
                modifier = Modifier.imePadding().navigationBarsPadding(),
            )
        }
    }
}

@DsPreview
@Composable
private fun Preview(@PreviewParameter(NewAgentStatePreviewProvider::class) state: NewAgentState) {
    NewAgentContent(
        state = rememberUpdatedState(state),
        onIntent = {},
        callbacks = NewAgentCallbacks(onBack = {}),
    )
}
