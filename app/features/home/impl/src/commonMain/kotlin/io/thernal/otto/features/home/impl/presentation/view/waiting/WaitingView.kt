package io.thernal.otto.features.home.impl.presentation.view.waiting

import androidx.compose.runtime.Composable
import io.thernal.otto.core.navigation.api.presentation.navigator.LocalNavigator
import io.thernal.otto.core.presentation.api.compose.state.collectAsState
import io.thernal.otto.core.presentation.api.viewmodel.creation.createViewModel
import io.thernal.otto.features.home.impl.presentation.view.waiting.contract.WaitingCallbacks
import io.thernal.otto.features.otto.api.presentation.navigation.OttoFilesSharedRoute
import io.thernal.otto.features.people.api.presentation.navigation.PeopleSharedRoute
import io.thernal.otto.features.sessions.api.presentation.navigation.SessionSharedRoute

/** The Waiting place. */
@Composable
internal fun WaitingView() {
    val viewModel = createViewModel<WaitingViewModel>()
    val store = viewModel.store
    val navigator = LocalNavigator.current
    WaitingContent(
        state = store.collectAsState(),
        onIntent = { intent -> store.postIntent(intent) },
        callbacks = WaitingCallbacks(
            onAgent = { macId, sessionId -> navigator.push(SessionSharedRoute(macId = macId, sessionId = sessionId)) },
            onFile = { fileId -> navigator.push(OttoFilesSharedRoute(fileId = fileId)) },
            onRequest = { requestId -> navigator.push(PeopleSharedRoute.Request(requestId = requestId)) },
        ),
    )
}
