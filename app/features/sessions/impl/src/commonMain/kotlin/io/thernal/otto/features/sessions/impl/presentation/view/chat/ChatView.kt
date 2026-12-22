package io.thernal.otto.features.sessions.impl.presentation.view.chat

import io.thernal.otto.features.sessions.api.presentation.navigation.NewAgentSharedRoute
import io.thernal.otto.features.sessions.api.presentation.navigation.SessionSharedRoute
import io.thernal.otto.features.sessions.impl.presentation.view.chat.contract.ChatCallbacks
import io.thernal.otto.features.sessions.impl.presentation.view.chat.contract.ChatEffect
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

@Composable
internal fun ChatView(route: SessionSharedRoute) {
    val viewModel = createAssistedViewModel<ChatViewModel, ChatViewModel.Factory> {
        create(macId = route.macId, sessionId = route.sessionId, anchor = route.anchor)
    }
    val store = viewModel.store
    val navigator = LocalNavigator.current
    val snackbarManager = LocalSnackbarManager.current
    val lookup = LocalStringLookup.current

    store.CollectEffects { effect ->
        when (effect) {
            is ChatEffect.Message -> snackbarManager.show(
                SnackbarMessage(text = effect.text.load(lookup), kind = SnackbarKind.Error),
            )

            ChatEffect.Closed -> navigator.popBack()

            is ChatEffect.Moved -> {
                navigator.replace(SessionSharedRoute(macId = route.macId, sessionId = effect.sessionId))
            }
        }
    }

    ChatContent(
        state = store.collectAsState(),
        onIntent = { intent -> store.postIntent(intent) },
        callbacks = ChatCallbacks(
            onBack = { navigator.popBack() },
            onParent = { parentId ->
                navigator.push(SessionSharedRoute(macId = route.macId, sessionId = parentId))
            },
            onNewAgent = { path -> navigator.push(NewAgentSharedRoute(macId = route.macId, path = path)) },
        ),
    )
}
