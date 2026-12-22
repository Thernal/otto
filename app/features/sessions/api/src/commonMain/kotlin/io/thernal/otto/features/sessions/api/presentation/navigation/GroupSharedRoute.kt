package io.thernal.otto.features.sessions.api.presentation.navigation

import androidx.compose.runtime.Immutable
import io.thernal.otto.core.navigation.api.presentation.model.Route

/**
 * A group's page: the agents a computer runs in one folder ([path], a repo's checkout or the folder they opened in),
 * as tabs, each its terminal; [sessionId] is the tab shown first, else the one that most needs the owner.
 */
@Immutable
data class GroupSharedRoute(
    val macId: String,
    val path: String,
    val title: String,
    val sessionId: String? = null,
) : Route
