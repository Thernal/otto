package io.thernal.otto.features.sessions.api.presentation.navigation

import androidx.compose.runtime.Immutable

/** Where in an agent's chat a link lands. */
@Immutable
sealed interface SessionAnchor {
    data class Ask(val askId: String) : SessionAnchor

    data object Permission : SessionAnchor

    data object Screen : SessionAnchor

    data object Failure : SessionAnchor

    data object Result : SessionAnchor
}
