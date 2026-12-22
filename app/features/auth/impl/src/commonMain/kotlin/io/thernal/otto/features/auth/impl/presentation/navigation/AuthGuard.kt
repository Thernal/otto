package io.thernal.otto.features.auth.impl.presentation.navigation

import io.thernal.otto.core.navigation.api.presentation.guard.GuardVerdict
import io.thernal.otto.core.navigation.api.presentation.guard.NavigationGuard
import io.thernal.otto.core.navigation.api.presentation.model.Route
import io.thernal.otto.features.auth.impl.domain.model.Access
import io.thernal.otto.features.auth.impl.domain.repository.AuthRepository
import io.thernal.otto.features.home.api.presentation.navigation.HomeSharedRoute
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/**
 * Where the user may be: signed out — sign-in only; signed in but not paired — pairing only; just paired — the
 * notifications step only; paired — anything but those, home when nothing is left. Every host revalidates when
 * the access changes, so signing in, pairing, answering the step and signing out move the user without a
 * screen navigating.
 */
class AuthGuard(
    authRepository: AuthRepository,
) : NavigationGuard {
    private val access = authRepository.access()

    // drop(1): a StateFlow replays its value on collect, and that value is not a change.
    override val invalidations: Flow<Unit> = access.drop(1).map { }

    override fun evaluate(
        old: ImmutableList<Route>,
        new: ImmutableList<Route>,
    ): GuardVerdict {
        val current = access.value
        if (current == Access.Unknown) {
            return GuardVerdict.Deferred(meanwhile = persistentListOf(AuthRoute.Pending)) { _ ->
                GuardVerdict.Resolved(stack = allowed(access = access.first { it != Access.Unknown }, stack = new))
            }
        }
        return GuardVerdict.Resolved(stack = allowed(access = current, stack = new))
    }

    private fun allowed(
        access: Access,
        stack: ImmutableList<Route>,
    ): ImmutableList<Route> {
        return when (access) {
            Access.SignedOut -> persistentListOf(AuthRoute.SignIn)

            Access.Unpaired -> persistentListOf(AuthRoute.Pair)

            Access.Notify -> persistentListOf(AuthRoute.Notify)

            Access.Paired, Access.Unknown -> {
                stack
                    .filterNot { route -> route is AuthRoute }
                    .ifEmpty { listOf(HomeSharedRoute) }
                    .toImmutableList()
            }
        }
    }
}
