package io.thernal.otto.features.sessions.api.presentation.navigation

import androidx.compose.runtime.Immutable
import io.thernal.otto.core.navigation.api.presentation.model.Route

/** A session: its terminal, among its project's; [anchor] is what a link names of its chat, which one without a terminal has. */
@Immutable
data class SessionSharedRoute(
    val macId: String,
    val sessionId: String,
    val anchor: SessionAnchor? = null,
) : Route
