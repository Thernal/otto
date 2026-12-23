package io.thernal.otto.features.otto.impl.presentation.navigation

import androidx.navigation3.runtime.EntryProviderScope
import io.thernal.otto.core.navigation.api.presentation.host.navEntry
import io.thernal.otto.core.navigation.api.presentation.model.Route
import io.thernal.otto.core.navigation.api.presentation.navigator.NavigationGraphProvider
import io.thernal.otto.features.otto.api.presentation.navigation.OttoFilesSharedRoute
import io.thernal.otto.features.otto.api.presentation.navigation.OttoSharedRoute
import io.thernal.otto.features.otto.impl.presentation.navigation.OttoViewerRoute
import io.thernal.otto.features.otto.impl.presentation.view.otto.OttoView
import io.thernal.otto.features.otto.impl.presentation.view.otto.file.OttoFilesView
import io.thernal.otto.features.otto.impl.presentation.view.viewer.OttoViewerView

/** Otto's page over another, the files agents handed over and their viewer; the home's tab is `OttoPaneRendererImpl`. */
class OttoGraphProvider : NavigationGraphProvider {
    override fun EntryProviderScope<Route>.provide() {
        navEntry<OttoSharedRoute> { OttoView() }
        navEntry<OttoFilesSharedRoute> { route -> OttoFilesView(route = route) }
        navEntry<OttoViewerRoute> { route -> OttoViewerView(route = route) }
    }
}
