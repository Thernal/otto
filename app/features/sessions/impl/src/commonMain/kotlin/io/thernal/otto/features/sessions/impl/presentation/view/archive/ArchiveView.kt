package io.thernal.otto.features.sessions.impl.presentation.view.archive

import androidx.compose.runtime.Composable
import io.thernal.otto.core.navigation.api.presentation.navigator.LocalNavigator
import io.thernal.otto.core.presentation.api.compose.state.collectAsState
import io.thernal.otto.core.presentation.api.viewmodel.creation.createViewModel
import io.thernal.otto.features.sessions.impl.presentation.navigation.ClosedChatRoute
import io.thernal.otto.features.sessions.impl.presentation.view.archive.contract.ArchiveCallbacks

@Composable
internal fun ArchiveView() {
    val viewModel = createViewModel<ArchiveViewModel>()
    val store = viewModel.store
    val navigator = LocalNavigator.current

    ArchiveContent(
        state = store.collectAsState(),
        onIntent = { intent -> store.postIntent(intent) },
        callbacks = ArchiveCallbacks(onOpen = { agent -> navigator.navigate(ClosedChatRoute(agent = agent)) }),
    )
}
