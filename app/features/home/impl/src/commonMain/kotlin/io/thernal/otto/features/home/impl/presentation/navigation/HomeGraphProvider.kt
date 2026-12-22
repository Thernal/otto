package io.thernal.otto.features.home.impl.presentation.navigation

import androidx.navigation3.runtime.EntryProviderScope
import io.thernal.otto.core.navigation.api.presentation.host.navEntry
import io.thernal.otto.core.navigation.api.presentation.model.Route
import io.thernal.otto.core.navigation.api.presentation.navigator.NavigationGraphProvider
import io.thernal.otto.features.home.api.presentation.navigation.HomeSharedRoute
import io.thernal.otto.features.home.impl.presentation.view.home.HomeView

class HomeGraphProvider : NavigationGraphProvider {
    override fun EntryProviderScope<Route>.provide() {
        navEntry<HomeSharedRoute> { HomeView() }
    }
}
