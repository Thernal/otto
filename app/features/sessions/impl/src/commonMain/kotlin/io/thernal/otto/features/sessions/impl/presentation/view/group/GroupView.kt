package io.thernal.otto.features.sessions.impl.presentation.view.group

import androidx.compose.runtime.Composable
import io.thernal.otto.core.navigation.api.presentation.navigator.LocalNavigator
import io.thernal.otto.core.presentation.api.compose.state.collectAsState
import io.thernal.otto.core.presentation.api.viewmodel.creation.createAssistedViewModel
import io.thernal.otto.features.sessions.api.presentation.navigation.GroupSharedRoute
import io.thernal.otto.features.sessions.api.presentation.navigation.NewAgentSharedRoute
import io.thernal.otto.features.sessions.api.presentation.navigation.SessionSharedRoute
import io.thernal.otto.features.sessions.impl.presentation.view.group.components.GroupFailures
import io.thernal.otto.features.sessions.impl.presentation.view.group.contract.GroupCallbacks
import io.thernal.otto.features.sessions.impl.presentation.view.group.model.GroupPlace

@Composable
internal fun GroupView(route: GroupSharedRoute) {
    val viewModel = createAssistedViewModel<GroupViewModel, GroupViewModel.Factory> {
        create(place = route.toGroupPlace())
    }
    val store = viewModel.store
    val navigator = LocalNavigator.current

    GroupFailures(viewModel = viewModel)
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

private fun GroupSharedRoute.toGroupPlace(): GroupPlace {
    return GroupPlace(macId = macId, path = path, title = title, sessionId = sessionId)
}
