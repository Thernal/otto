package io.thernal.otto.features.home.impl.presentation.view.home.contract

import io.thernal.otto.core.navigation.api.presentation.model.Route
import io.thernal.otto.features.home.impl.presentation.navigation.HomeRoute
import io.thernal.otto.features.home.impl.presentation.view.home.model.HomeTab
import kotlinx.collections.immutable.ImmutableList

sealed interface HomeIntent {
    data class Select(
        val tab: HomeTab,
    ) : HomeIntent

    /** A page over the place shown: the archive over Projects, the settings over Numbers. */
    data class Open(
        val route: HomeRoute,
    ) : HomeIntent

    /** The places' host's stack, as the host writes it back — back from a place, a guard's rewrite. */
    data class ChangeStack(
        val stack: ImmutableList<Route>,
    ) : HomeIntent
}
