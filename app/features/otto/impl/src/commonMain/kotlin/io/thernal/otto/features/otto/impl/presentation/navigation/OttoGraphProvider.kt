package io.thernal.otto.features.otto.impl.presentation.navigation

import io.thernal.otto.features.otto.api.presentation.navigation.OttoSharedRoute
import io.thernal.otto.features.otto.impl.presentation.view.otto.OttoView
import io.thernal.otto.features.otto.impl.presentation.view.viewer.OttoViewerView
import androidx.navigation3.runtime.EntryProviderScope
import io.thernal.otto.core.navigation.api.presentation.host.navEntry
import io.thernal.otto.core.navigation.api.presentation.model.Route
import io.thernal.otto.core.navigation.api.presentation.navigator.NavigationGraphProvider

/**
 * The chat as another feature asks for it, full screen, and the file viewer; as a tab of the home it is
 * drawn by `OttoPaneRendererImpl`.
 */
class OttoGraphProvider : NavigationGraphProvider {
    override fun EntryProviderScope<Route>.provide() {
        navEntry<OttoViewerRoute> { route -> OttoViewerView(route = route) }
        navEntry<OttoSharedRoute> { route -> OttoView(isSearchOpened = route.isSearch) }
    }
}
