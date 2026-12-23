package io.thernal.otto.features.home.impl.presentation.view.home.contract

import androidx.compose.runtime.Immutable
import io.thernal.otto.core.navigation.api.presentation.model.Route
import io.thernal.otto.features.home.impl.presentation.navigation.HomeRoute
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/**
 * [stack] is the places' host's: Projects at its root, the place chosen on top — Otto's as the app opens — so back from a place goes to Projects —
 * any [Route], since a guard may rewrite it. [waiting] is how many things wait in Waiting but what was put off,
 * [asks] how many of them need the owner to go on.
 */
@Immutable
data class HomeState(
    val stack: ImmutableList<Route> = persistentListOf(HomeRoute.Projects, HomeRoute.Otto),
    val waiting: Int = 0,
    val asks: Int = 0,
)
