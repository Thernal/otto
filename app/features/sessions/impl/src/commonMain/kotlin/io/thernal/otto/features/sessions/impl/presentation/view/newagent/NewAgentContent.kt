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
import io.thernal.otto.core.designsystem.components.ot.OtAppBar
import io.thernal.otto.core.designsystem.components.page.DsPage
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.components.NewAgentInput
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.components.NewAgentOptions
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.components.NewAgentPicker
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.components.NewAgentPickerCallbacks
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.components.NewAgentStart
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.components.NewAgentThread
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.contract.NewAgentCallbacks
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.contract.NewAgentIntent
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.contract.NewAgentState
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.folder.NewAgentFoldersContent
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.mapper.toDraft
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.mapper.toFoldersState
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.mapper.toInputState
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.mapper.toNewsState
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.mapper.toOptionsState
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.mapper.toPickerState
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.preview.NewAgentStatePreviewProvider
import org.jetbrains.compose.resources.stringResource
import otto.features.sessions.impl.generated.resources.Res
import otto.features.sessions.impl.generated.resources.new_agent_title

/** A new agent: what it is to do, and under it where and how it works, and Start. */
@Composable
internal fun NewAgentContent(
    state: State<NewAgentState>,
    onIntent: (NewAgentIntent) -> Unit,
    callbacks: NewAgentCallbacks,
    modifier: Modifier = Modifier,
) {
    val folders = state.toFoldersState()
    DsPage(modifier = modifier) {
        if (folders.value.isOpen) {
            NewAgentFoldersContent(
                state = folders,
                onIntent = { intent -> onIntent(NewAgentIntent.Folders(intent = intent)) },
            )
        } else {
            NewAgentForm(state = state, onIntent = onIntent, callbacks = callbacks)
        }
    }
}

@Composable
private fun NewAgentForm(
    state: State<NewAgentState>,
    onIntent: (NewAgentIntent) -> Unit,
    callbacks: NewAgentCallbacks,
) {
    Column(modifier = Modifier.fillMaxSize().imePadding().navigationBarsPadding()) {
        OtAppBar(title = stringResource(Res.string.new_agent_title), onBack = callbacks.onBack)
        NewAgentThread(state = state.toNewsState(), onRetry = { onIntent(NewAgentIntent.Retry) })
        NewAgentInput(
            draft = state.toDraft(),
            onDraft = { text -> onIntent(NewAgentIntent.Draft(text)) },
            modifier = Modifier.weight(1f),
        )
        NewAgentPicker(
            state = state.toPickerState(),
            callbacks = NewAgentPickerCallbacks(
                onChoose = { index -> onIntent(NewAgentIntent.Choose(index)) },
                onBranch = { name -> onIntent(NewAgentIntent.Branch(name)) },
                onBrowse = { onIntent(NewAgentIntent.Browse) },
                onDismiss = { onIntent(NewAgentIntent.Dismiss) },
            ),
        )
        NewAgentOptions(
            state = state.toOptionsState(),
            onOpen = { option -> onIntent(NewAgentIntent.Open(option)) },
        )
        NewAgentStart(state = state.toInputState(), onStart = { onIntent(NewAgentIntent.Start) })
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
