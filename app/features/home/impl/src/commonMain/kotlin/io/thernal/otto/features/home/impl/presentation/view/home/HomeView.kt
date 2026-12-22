package io.thernal.otto.features.home.impl.presentation.view.home

import androidx.compose.runtime.Composable
import io.thernal.otto.core.presentation.api.compose.state.collectAsState
import io.thernal.otto.core.presentation.api.viewmodel.creation.createViewModel

@Composable
internal fun HomeView() {
    val viewModel = createViewModel<HomeViewModel>()
    val store = viewModel.store

    HomeContent(
        state = store.collectAsState(),
        onIntent = { intent -> store.postIntent(intent) },
    )
}
