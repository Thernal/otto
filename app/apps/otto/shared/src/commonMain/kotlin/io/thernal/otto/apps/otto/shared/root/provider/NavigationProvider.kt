package io.thernal.otto.apps.otto.shared.root.provider

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.navigation3.runtime.EntryProviderScope
import io.thernal.otto.apps.otto.shared.root.contract.RootState
import io.thernal.otto.core.navigation.api.presentation.host.NavigationHost
import io.thernal.otto.core.navigation.api.presentation.model.NavigationHostParams
import io.thernal.otto.core.navigation.api.presentation.model.Route
import io.thernal.otto.core.navigation.api.presentation.navigator.NavigationGraphProvider
import io.thernal.otto.core.presentation.api.compose.state.select
import kotlinx.collections.immutable.ImmutableList

@Composable
internal fun NavigationProvider(
    state: State<RootState>,
    graphProviders: Set<NavigationGraphProvider>,
    onBackStackChange: (ImmutableList<Route>) -> Unit,
) {
    val backStack by state.select { root -> root.backStack }
    NavigationHost(
        params = NavigationHostParams(
            backStack = backStack,
            onBackStackChange = onBackStackChange,
        ),
    ) {
        registerAll(graphProviders)
    }
}

private fun EntryProviderScope<Route>.registerAll(graphProviders: Set<NavigationGraphProvider>) {
    for (provider in graphProviders) {
        with(provider) { provide() }
    }
}
