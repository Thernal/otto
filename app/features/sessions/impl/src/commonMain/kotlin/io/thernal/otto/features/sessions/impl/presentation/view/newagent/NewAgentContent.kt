package io.thernal.otto.features.sessions.impl.presentation.view.newagent

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewParameter
import io.thernal.otto.core.designsystem.components.ot.OtAppBar
import io.thernal.otto.core.designsystem.components.page.DsPage
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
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

/** A new agent: what it is to do, under it where and how it works, and Start at the bottom. */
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
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = OtSpace.s12, end = OtSpace.s12, top = OtSpace.s8, bottom = OtSpace.s24),
            verticalArrangement = Arrangement.spacedBy(OtSpace.s24),
        ) {
            NewAgentInput(draft = state.toDraft(), onDraft = { text -> onIntent(NewAgentIntent.Draft(text)) })
            NewAgentThread(state = state.toNewsState(), onRetry = { onIntent(NewAgentIntent.Retry) })
            NewAgentOptions(
                state = state.toOptionsState(),
                onOpen = { option -> onIntent(NewAgentIntent.Open(option)) },
            )
        }
        NewAgentStart(state = state.toInputState(), onStart = { onIntent(NewAgentIntent.Start) })
    }
    NewAgentPicker(
        state = state.toPickerState(),
        callbacks = NewAgentPickerCallbacks(
            onChoose = { index -> onIntent(NewAgentIntent.Choose(index)) },
            onBranch = { name -> onIntent(NewAgentIntent.Branch(name)) },
            onBrowse = { onIntent(NewAgentIntent.Browse) },
            onDismiss = { onIntent(NewAgentIntent.Dismiss) },
        ),
    )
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
