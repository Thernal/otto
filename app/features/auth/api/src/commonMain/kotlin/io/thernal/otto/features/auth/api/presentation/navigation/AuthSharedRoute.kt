package io.thernal.otto.features.auth.api.presentation.navigation

import androidx.compose.runtime.Immutable
import io.thernal.otto.core.navigation.api.presentation.model.Route

@Immutable
sealed interface AuthSharedRoute : Route {
    /** Pairing again at a Mac while this phone is paired — how it pins that Mac's keys; back once it is done. */
    @Immutable
    data object PairAgain : AuthSharedRoute
}
