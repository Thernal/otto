package io.thernal.otto.apps.otto.shared.root.contract

import io.thernal.otto.core.navigation.api.presentation.model.Route
import kotlinx.collections.immutable.ImmutableList

sealed interface RootIntent {
    data class ChangeBackStack(
        val backStack: ImmutableList<Route>,
    ) : RootIntent
}
