package io.thernal.otto.apps.otto.shared.root.contract

import io.thernal.otto.core.navigation.api.presentation.model.Route
import io.thernal.otto.features.home.api.presentation.navigation.HomeSharedRoute
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

data class RootState(
    val backStack: ImmutableList<Route> = persistentListOf(HomeSharedRoute),
)
