package io.thernal.otto.features.sessions.impl.presentation.navigation

import androidx.compose.runtime.Immutable
import io.thernal.otto.core.navigation.api.presentation.model.Route
import io.thernal.otto.features.sessions.api.domain.model.ArchivedAgent

/** A closed agent's chat, read-only; [agent] is carried, as a search finds ones the database no longer lists. */
@Immutable
internal data class ClosedChatRoute(
    val agent: ArchivedAgent,
) : Route
