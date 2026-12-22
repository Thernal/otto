package io.thernal.otto.features.sessions.api.presentation.navigation

import androidx.compose.runtime.Immutable
import io.thernal.otto.core.navigation.api.presentation.model.Route

/** A session's chat, at [anchor] when a link names one; else at its end. */
@Immutable
data class SessionSharedRoute(
    val macId: String,
    val sessionId: String,
    val anchor: SessionAnchor? = null,
) : Route
