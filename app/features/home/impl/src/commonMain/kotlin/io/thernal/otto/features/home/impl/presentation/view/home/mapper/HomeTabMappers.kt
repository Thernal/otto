package io.thernal.otto.features.home.impl.presentation.view.home.mapper

import io.thernal.otto.core.navigation.api.presentation.model.Route
import io.thernal.otto.features.home.impl.presentation.navigation.HomeRoute
import io.thernal.otto.features.home.impl.presentation.view.home.model.HomeTab
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

internal fun HomeTab.toHomeStack(): ImmutableList<Route> {
    return when (this) {
        HomeTab.Projects -> persistentListOf(HomeRoute.Projects)
        HomeTab.Otto -> persistentListOf(HomeRoute.Projects, HomeRoute.Otto)
        HomeTab.Waiting -> persistentListOf(HomeRoute.Projects, HomeRoute.Waiting)
        HomeTab.Numbers -> persistentListOf(HomeRoute.Projects, HomeRoute.Numbers)
    }
}

/** The place the stack shows: the archive is Projects', the settings Numbers'; Projects for a route a guard put there. */
internal fun List<Route>.toHomeTab(): HomeTab {
    return when (lastOrNull()) {
        HomeRoute.Otto -> HomeTab.Otto
        HomeRoute.Waiting -> HomeTab.Waiting
        HomeRoute.Numbers, HomeRoute.Settings -> HomeTab.Numbers
        else -> HomeTab.Projects
    }
}
