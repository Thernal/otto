package io.thernal.otto.features.home.impl.presentation.navigation

import androidx.compose.runtime.Immutable
import io.thernal.otto.core.navigation.api.presentation.model.Route

/**
 * The places' own host: Projects at its root — where the app opens — and over it the place chosen; the archive over
 * Projects, the settings over Numbers.
 */
@Immutable
sealed interface HomeRoute : Route {
    data object Projects : HomeRoute

    data object Otto : HomeRoute

    data object Waiting : HomeRoute

    data object Numbers : HomeRoute

    data object Archive : HomeRoute

    data object Settings : HomeRoute
}
