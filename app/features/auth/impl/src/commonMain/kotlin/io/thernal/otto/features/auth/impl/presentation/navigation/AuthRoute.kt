package io.thernal.otto.features.auth.impl.presentation.navigation

import androidx.compose.runtime.Immutable
import io.thernal.otto.core.navigation.api.presentation.model.Route
import io.thernal.otto.core.navigation.api.presentation.model.TransientRoute

/** The screens before the app: [AuthGuard] alone puts them on the stack and takes them off. */
@Immutable
internal sealed interface AuthRoute : Route {
    @Immutable
    data object SignIn : AuthRoute

    @Immutable
    data object Pair : AuthRoute

    @Immutable
    data object Notify : AuthRoute

    /** Shown while the stored session is read at start. */
    @Immutable
    data object Pending : AuthRoute, TransientRoute
}
