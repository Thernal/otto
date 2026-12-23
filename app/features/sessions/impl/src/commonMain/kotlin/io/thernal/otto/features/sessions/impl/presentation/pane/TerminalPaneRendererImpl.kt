package io.thernal.otto.features.sessions.impl.presentation.pane

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.core.presentation.api.compose.state.collectAsState
import io.thernal.otto.core.presentation.api.viewmodel.creation.createAssistedViewModel
import io.thernal.otto.features.sessions.api.presentation.pane.TerminalPaneParams
import io.thernal.otto.features.sessions.api.presentation.pane.TerminalPaneRenderer
import io.thernal.otto.features.sessions.impl.presentation.view.group.GroupViewModel
import io.thernal.otto.features.sessions.impl.presentation.view.group.components.GroupFailures
import io.thernal.otto.features.sessions.impl.presentation.view.group.components.GroupTerminal
import io.thernal.otto.features.sessions.impl.presentation.view.group.model.GroupPlace

class TerminalPaneRendererImpl : TerminalPaneRenderer {
    @Composable
    override fun Render(
        params: TerminalPaneParams,
        modifier: Modifier,
    ) {
        // A session of its own each: another computer's, or the one that follows a renewed one.
        val key = "terminal|${params.macId}|${params.sessionId}"
        val viewModel = createAssistedViewModel<GroupViewModel, GroupViewModel.Factory>(key = key) {
            create(place = GroupPlace(macId = params.macId, path = null, title = "", sessionId = params.sessionId))
        }

        GroupFailures(viewModel = viewModel)
        GroupTerminal(
            group = viewModel.store.collectAsState().value,
            onIntent = { intent -> viewModel.store.postIntent(intent) },
            onSpeak = params.onSpeak,
            modifier = modifier
                .background(OtTheme.colors.background01)
                .navigationBarsPadding()
                .imePadding(),
        )
    }
}
