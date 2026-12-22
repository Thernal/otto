package io.thernal.otto.features.sessions.api.presentation.navigation

import androidx.compose.runtime.Immutable
import io.thernal.otto.core.navigation.api.presentation.model.Route

/**
 * The load: the budget, who holds it, the accounts and the memory — of the computer [macId], the one the Agents tab
 * shows; with none named, the first that reports a budget.
 */
@Immutable
data class LoadSharedRoute(
    val macId: String? = null,
) : Route
