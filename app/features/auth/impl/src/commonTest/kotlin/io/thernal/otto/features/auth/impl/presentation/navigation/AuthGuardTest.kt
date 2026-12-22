package io.thernal.otto.features.auth.impl.presentation.navigation

import dev.mokkery.answering.returns
import dev.mokkery.every
import dev.mokkery.mock
import io.thernal.otto.core.navigation.api.presentation.guard.GuardVerdict
import io.thernal.otto.core.navigation.api.presentation.model.Route
import io.thernal.otto.core.navigation.impl.domain.guard.NavigationGuardRunnerImpl
import io.thernal.otto.features.auth.api.presentation.navigation.AuthSharedRoute
import io.thernal.otto.features.auth.impl.domain.model.Access
import io.thernal.otto.features.auth.impl.domain.repository.AuthRepository
import io.thernal.otto.features.home.api.presentation.navigation.HomeSharedRoute
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.flow.MutableStateFlow

class AuthGuardTest {
    private val home = persistentListOf<Route>(HomeSharedRoute)

    @Test
    fun `a signed out user sees sign in alone`() {
        val verdict = runner(
            Access.SignedOut,
        ).resolve(old = home, new = persistentListOf(HomeSharedRoute, OtherRoute))

        assertEquals(persistentListOf<Route>(AuthRoute.SignIn), verdict.stack)
    }

    @Test
    fun `signing in moves the user from sign in to pairing`() {
        val signIn = persistentListOf<Route>(AuthRoute.SignIn)

        val verdict = runner(Access.Unpaired).resolve(old = signIn, new = signIn)

        assertEquals(persistentListOf<Route>(AuthRoute.Pair), verdict.stack)
    }

    @Test
    fun `pairing moves the user to the notifications step`() {
        val pair = persistentListOf<Route>(AuthRoute.Pair)

        val verdict = runner(Access.Notify).resolve(old = pair, new = pair)

        assertEquals(persistentListOf<Route>(AuthRoute.Notify), verdict.stack)
    }

    @Test
    fun `answering the notifications step moves the user home`() {
        val notify = persistentListOf<Route>(AuthRoute.Notify)

        val verdict = runner(Access.Paired).resolve(old = notify, new = notify)

        assertEquals(home, verdict.stack)
    }

    @Test
    fun `a paired user keeps the stack`() {
        val stack = persistentListOf(HomeSharedRoute, OtherRoute)

        val verdict = runner(Access.Paired).resolve(old = home, new = stack)

        assertEquals(stack, verdict.stack)
    }

    @Test
    fun `a paired user may pair again at a Mac`() {
        val stack = persistentListOf(HomeSharedRoute, AuthSharedRoute.PairAgain)

        val verdict = runner(Access.Paired).resolve(old = home, new = stack)

        assertEquals(stack, verdict.stack)
    }

    @Test
    fun `the pending page shows while the session is read`() {
        val verdict = runner(Access.Unknown).resolveDeferrable(old = home, new = home)

        assertIs<GuardVerdict.Deferred>(verdict)
        assertEquals(persistentListOf<Route>(AuthRoute.Pending), verdict.meanwhile)
    }

    private fun runner(access: Access): NavigationGuardRunnerImpl {
        val authRepository = mock<AuthRepository> {
            every { access() } returns MutableStateFlow(access)
        }
        return NavigationGuardRunnerImpl(listOf(AuthGuard(authRepository = authRepository)))
    }

    private data object OtherRoute : Route
}
