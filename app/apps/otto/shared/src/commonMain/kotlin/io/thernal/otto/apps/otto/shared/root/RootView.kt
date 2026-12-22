package io.thernal.otto.apps.otto.shared.root

import androidx.compose.runtime.Composable
import io.thernal.otto.apps.otto.shared.root.contract.RootIntent
import io.thernal.otto.apps.otto.shared.root.provider.NavigationProvider
import io.thernal.otto.apps.otto.shared.root.provider.OverlayProvider
import io.thernal.otto.core.navigation.api.presentation.navigator.NavigationGraphProvider
import io.thernal.otto.core.presentation.api.compose.state.collectAsState
import io.thernal.otto.core.presentation.api.viewmodel.creation.createViewModel

@Composable
fun RootView(graphProviders: Set<NavigationGraphProvider>) {
    val viewModel = createViewModel<RootViewModel>()
    val store = viewModel.store
    val state = store.collectAsState()

    OverlayProvider {
        NavigationProvider(
            state = state,
            graphProviders = graphProviders,
            onBackStackChange = { next -> store.postIntent(RootIntent.ChangeBackStack(next)) },
        )
    }
}
