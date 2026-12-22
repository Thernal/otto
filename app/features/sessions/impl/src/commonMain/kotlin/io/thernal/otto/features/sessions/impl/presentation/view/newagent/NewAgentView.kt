package io.thernal.otto.features.sessions.impl.presentation.view.newagent

import androidx.compose.runtime.Composable
import otto.features.sessions.impl.generated.resources.Res
import otto.features.sessions.impl.generated.resources.new_agent_check_text
import otto.features.sessions.impl.generated.resources.new_agent_check_title
import io.thernal.otto.core.designsystem.overlay.api.domain.snackbar.SnackbarKind
import io.thernal.otto.core.designsystem.overlay.api.domain.snackbar.SnackbarMessage
import io.thernal.otto.core.designsystem.overlay.api.presentation.snackbar.LocalSnackbarManager
import io.thernal.otto.core.navigation.api.presentation.navigator.LocalNavigator
import io.thernal.otto.core.presentation.api.compose.effect.CollectEffects
import io.thernal.otto.core.presentation.api.compose.state.collectAsState
import io.thernal.otto.core.presentation.api.string.LocalStringLookup
import io.thernal.otto.core.presentation.api.string.load
import io.thernal.otto.core.presentation.api.viewmodel.creation.createAssistedViewModel
import io.thernal.otto.features.commands.api.presentation.check.rememberUserCheck
import io.thernal.otto.features.sessions.api.presentation.navigation.NewAgentSharedRoute
import io.thernal.otto.features.sessions.api.presentation.navigation.SessionSharedRoute
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.contract.NewAgentCallbacks
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.contract.NewAgentEffect
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.contract.NewAgentIntent
import org.jetbrains.compose.resources.getString

@Composable
internal fun NewAgentView(route: NewAgentSharedRoute) {
    val viewModel = createAssistedViewModel<NewAgentViewModel, NewAgentViewModel.Factory> {
        create(route = route)
    }
    val store = viewModel.store
    val navigator = LocalNavigator.current
    val snackbarManager = LocalSnackbarManager.current
    val lookup = LocalStringLookup.current
    val userCheck = rememberUserCheck()

    store.CollectEffects { effect ->
        when (effect) {
            is NewAgentEffect.Check -> {
                val isConfirmed = userCheck.confirm(
                    title = getString(Res.string.new_agent_check_title),
                    subtitle = getString(Res.string.new_agent_check_text, effect.computer),
                )
                if (isConfirmed) {
                    store.postIntent(NewAgentIntent.Confirmed)
                }
            }

            is NewAgentEffect.Opened -> navigator.replace(
                SessionSharedRoute(macId = effect.macId, sessionId = effect.sessionId),
            )

            NewAgentEffect.Left -> navigator.popBack()

            is NewAgentEffect.Failed -> snackbarManager.show(
                SnackbarMessage(text = effect.reason.load(lookup), kind = SnackbarKind.Error),
            )
        }
    }

    NewAgentContent(
        state = store.collectAsState(),
        onIntent = { intent -> store.postIntent(intent) },
        callbacks = NewAgentCallbacks(onBack = { navigator.popBack() }),
    )
}
