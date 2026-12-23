package io.thernal.otto.features.sessions.impl.presentation.navigation

import androidx.navigation3.runtime.EntryProviderScope
import io.thernal.otto.core.navigation.api.presentation.host.navEntry
import io.thernal.otto.core.navigation.api.presentation.model.Route
import io.thernal.otto.core.navigation.api.presentation.navigator.NavigationGraphProvider
import io.thernal.otto.features.sessions.api.presentation.navigation.GroupSharedRoute
import io.thernal.otto.features.sessions.api.presentation.navigation.LoadSharedRoute
import io.thernal.otto.features.sessions.api.presentation.navigation.NewAgentSharedRoute
import io.thernal.otto.features.sessions.api.presentation.navigation.SessionSharedRoute
import io.thernal.otto.features.sessions.impl.presentation.view.chat.ChatView
import io.thernal.otto.features.sessions.impl.presentation.view.closed.ClosedChatView
import io.thernal.otto.features.sessions.impl.presentation.view.group.GroupView
import io.thernal.otto.features.sessions.impl.presentation.view.load.LoadView
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.NewAgentView

class SessionsGraphProvider : NavigationGraphProvider {
    override fun EntryProviderScope<Route>.provide() {
        navEntry<SessionSharedRoute> { route -> GroupView(route = route) }
        navEntry<AgentChatRoute> { route -> ChatView(route = route) }
        navEntry<GroupSharedRoute> { route -> GroupView(route = route) }
        navEntry<NewAgentSharedRoute> { route -> NewAgentView(route = route) }
        navEntry<ClosedChatRoute> { route -> ClosedChatView(route = route) }
        navEntry<LoadSharedRoute> { route -> LoadView(route = route) }
    }
}
