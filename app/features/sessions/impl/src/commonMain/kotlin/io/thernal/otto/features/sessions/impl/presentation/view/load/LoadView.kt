package io.thernal.otto.features.sessions.impl.presentation.view.load

import androidx.compose.runtime.Composable
import io.thernal.otto.core.navigation.api.presentation.navigator.LocalNavigator
import io.thernal.otto.core.presentation.api.compose.state.collectAsState
import io.thernal.otto.core.presentation.api.viewmodel.creation.createAssistedViewModel
import io.thernal.otto.features.sessions.api.presentation.navigation.LoadSharedRoute
import io.thernal.otto.features.sessions.impl.presentation.view.load.contract.LoadCallbacks
import io.thernal.otto.features.sessions.impl.presentation.view.load.contract.LoadIntent

@Composable
internal fun LoadView(route: LoadSharedRoute) {
    val viewModel = createAssistedViewModel<LoadViewModel, LoadViewModel.Factory> { create(route = route) }
    val navigator = LocalNavigator.current
    val store = viewModel.store

    LoadContent(
        state = store.collectAsState(),
        callbacks = LoadCallbacks(
            onBack = { navigator.popBack() },
            onChoose = { macId -> store.postIntent(LoadIntent.Choose(macId = macId)) },
            onAgree = { topic, on -> store.postIntent(LoadIntent.Agree(topic = topic, on = on)) },
        ),
    )
}
