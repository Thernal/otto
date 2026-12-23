package io.thernal.otto.features.sessions.impl.presentation.view.group

import androidx.compose.runtime.Composable
import io.thernal.otto.core.navigation.api.presentation.navigator.LocalNavigator
import io.thernal.otto.core.presentation.api.compose.state.collectAsState
import io.thernal.otto.core.presentation.api.viewmodel.creation.createAssistedViewModel
import io.thernal.otto.features.sessions.api.presentation.navigation.GroupSharedRoute
import io.thernal.otto.features.sessions.api.presentation.navigation.NewAgentSharedRoute
import io.thernal.otto.features.sessions.api.presentation.navigation.SessionSharedRoute
import io.thernal.otto.features.sessions.impl.presentation.navigation.AgentChatRoute
import io.thernal.otto.features.sessions.impl.presentation.view.group.components.GroupFailures
import io.thernal.otto.features.sessions.impl.presentation.view.group.contract.GroupCallbacks
import io.thernal.otto.features.sessions.impl.presentation.view.group.model.GroupPlace

@Composable
internal fun GroupView(route: GroupSharedRoute) {
    GroupView(
        place = GroupPlace(
            macId = route.macId,
            sessionId = route.sessionId,
            project = route.project,
            title = route.title,
        ),
    )
}

/** An agent a link or a list names, among its project's. */
@Composable
internal fun GroupView(route: SessionSharedRoute) {
    GroupView(
        place = GroupPlace(macId = route.macId, sessionId = route.sessionId),
        onChat = { sessionId -> AgentChatRoute(macId = route.macId, sessionId = sessionId, anchor = route.anchor) },
    )
}

@Composable
private fun GroupView(
    place: GroupPlace,
    onChat: (sessionId: String) -> AgentChatRoute = { sessionId ->
        AgentChatRoute(macId = place.macId, sessionId = sessionId)
    },
) {
    val viewModel = createAssistedViewModel<GroupViewModel, GroupViewModel.Factory> { create(place = place) }
    val store = viewModel.store
    val navigator = LocalNavigator.current

    GroupFailures(viewModel = viewModel)
    GroupContent(
        state = store.collectAsState(),
        onIntent = { intent -> store.postIntent(intent) },
        callbacks = GroupCallbacks(
            onBack = { navigator.popBack() },
            onChat = { sessionId -> navigator.push(onChat(sessionId)) },
            onNewAgent = { folder -> navigator.push(NewAgentSharedRoute(macId = place.macId, path = folder)) },
        ),
    )
}
