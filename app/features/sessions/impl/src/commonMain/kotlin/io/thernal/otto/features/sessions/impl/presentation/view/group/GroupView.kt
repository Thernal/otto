package io.thernal.otto.features.sessions.impl.presentation.view.group

import androidx.compose.runtime.Composable
import io.thernal.otto.core.designsystem.overlay.api.domain.snackbar.SnackbarKind
import io.thernal.otto.core.designsystem.overlay.api.domain.snackbar.SnackbarMessage
import io.thernal.otto.core.designsystem.overlay.api.presentation.snackbar.LocalSnackbarManager
import io.thernal.otto.core.navigation.api.presentation.navigator.LocalNavigator
import io.thernal.otto.core.presentation.api.compose.effect.CollectEffects
import io.thernal.otto.core.presentation.api.compose.state.collectAsState
import io.thernal.otto.core.presentation.api.string.LocalStringLookup
import io.thernal.otto.core.presentation.api.string.load
import io.thernal.otto.core.presentation.api.viewmodel.creation.createAssistedViewModel
import io.thernal.otto.features.sessions.api.presentation.navigation.GroupSharedRoute
import io.thernal.otto.features.sessions.api.presentation.navigation.NewAgentSharedRoute
import io.thernal.otto.features.sessions.api.presentation.navigation.SessionSharedRoute
import io.thernal.otto.features.sessions.impl.presentation.view.group.contract.GroupCallbacks
import io.thernal.otto.features.sessions.impl.presentation.view.group.contract.GroupEffect

@Composable
internal fun GroupView(route: GroupSharedRoute) {
    val viewModel = createAssistedViewModel<GroupViewModel, GroupViewModel.Factory> { create(route = route) }
    val store = viewModel.store
    val navigator = LocalNavigator.current
    val snackbarManager = LocalSnackbarManager.current
    val lookup = LocalStringLookup.current

    store.CollectEffects { effect ->
        when (effect) {
            is GroupEffect.Failed -> snackbarManager.show(
                SnackbarMessage(text = effect.reason.load(lookup), kind = SnackbarKind.Error),
            )
        }
    }

    GroupContent(
        state = store.collectAsState(),
        onIntent = { intent -> store.postIntent(intent) },
        callbacks = GroupCallbacks(
            onBack = { navigator.popBack() },
            onChat = { sessionId -> navigator.push(SessionSharedRoute(macId = route.macId, sessionId = sessionId)) },
            onNewAgent = { navigator.push(NewAgentSharedRoute(macId = route.macId, path = route.path)) },
        ),
    )
}
