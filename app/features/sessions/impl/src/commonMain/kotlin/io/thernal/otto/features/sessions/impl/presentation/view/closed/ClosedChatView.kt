package io.thernal.otto.features.sessions.impl.presentation.view.closed

import androidx.compose.runtime.Composable
import io.thernal.otto.core.navigation.api.presentation.navigator.LocalNavigator
import io.thernal.otto.core.presentation.api.compose.state.collectAsState
import io.thernal.otto.core.presentation.api.viewmodel.creation.createAssistedViewModel
import io.thernal.otto.features.sessions.impl.presentation.navigation.ClosedChatRoute
import io.thernal.otto.features.sessions.impl.presentation.view.closed.contract.ClosedChatCallbacks
import io.thernal.otto.features.sessions.impl.presentation.view.closed.mapper.toReopenRoute

@Composable
internal fun ClosedChatView(route: ClosedChatRoute) {
    val viewModel = createAssistedViewModel<ClosedChatViewModel, ClosedChatViewModel.Factory> {
        create(agent = route.agent)
    }
    val store = viewModel.store
    val navigator = LocalNavigator.current

    ClosedChatContent(
        state = store.collectAsState(),
        onIntent = { intent -> store.postIntent(intent) },
        callbacks = ClosedChatCallbacks(
            onBack = { navigator.popBack() },
            onReopen = { navigator.navigate(route.agent.toReopenRoute()) },
        ),
    )
}
