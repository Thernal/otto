package io.thernal.otto.core.navigation.impl.domain

import io.thernal.otto.core.navigation.api.presentation.back.BackCallback
import io.thernal.otto.core.navigation.api.presentation.back.BackDispatcher
import io.thernal.otto.core.navigation.api.presentation.guard.BlockReason
import io.thernal.otto.core.navigation.api.presentation.guard.GuardVerdict
import io.thernal.otto.core.navigation.api.presentation.guard.NavigationGuard
import io.thernal.otto.core.navigation.api.presentation.guard.NavigationGuardRunner
import io.thernal.otto.core.navigation.api.presentation.log.NavigationEvent
import io.thernal.otto.core.navigation.api.presentation.log.NavigationEventSink
import io.thernal.otto.core.navigation.api.presentation.model.Route
import io.thernal.otto.core.navigation.api.presentation.navigator.NavigationOutcome
import io.thernal.otto.core.navigation.api.presentation.navigator.Navigator
import io.thernal.otto.core.navigation.api.presentation.navigator.pop
import io.thernal.otto.core.navigation.impl.domain.back.BackDispatcherImpl
import io.thernal.otto.core.navigation.impl.domain.guard.NavigationGuardRunnerImpl
import io.thernal.otto.core.navigation.impl.domain.navigator.BackStackNavigator
import kotlinx.collections.immutable.toImmutableList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BackStackNavigatorTest {
    private data object Root : Route
    private data object Details : Route
    private data object Edit : Route
    private data object SignIn : Route

    private data class Denied(override val message: String) : BlockReason

    private val deferringOnDetails = NavigationGuard { old, new ->
        if (new.contains(Details)) {
            GuardVerdict.Deferred(meanwhile = old) { GuardVerdict.Resolved(new) }
        } else {
            GuardVerdict.Resolved(new)
        }
    }

    /** Refuses any proposal containing [route] by handing the previous stack back. */
    private fun rejecting(route: Route): NavigationGuard {
        return NavigationGuard { old, new ->
            if (new.contains(route)) {
                GuardVerdict.Resolved(old, Denied("denied"))
            } else {
                GuardVerdict.Resolved(new)
            }
        }
    }

    private fun redirecting(
        from: Route,
        to: Route,
    ): NavigationGuard {
        return NavigationGuard { _, new ->
            val rewritten = new.map { route ->
                if (route == from) {
                    to
                } else {
                    route
                }
            }
            GuardVerdict.Resolved(rewritten.toImmutableList())
        }
    }

    /** Mirrors how `NavigationHost` wires a navigator over an external, caller-owned back stack. */
    private class Harness(
        initial: List<Route>,
        guardRunner: NavigationGuardRunner = NavigationGuardRunnerImpl(emptyList()),
    ) {
        var backStack: List<Route> = initial
            private set

        val events = mutableListOf<NavigationEvent>()

        /** Every deferral the navigator handed on, with the stack its command attempted. */
        val deferrals = mutableListOf<List<Route>>()

        var moves = 0
            private set

        val backDispatcher: BackDispatcher = BackDispatcherImpl()

        val navigator: Navigator = BackStackNavigator(
            buildBackStack = { builder -> backStack = backStack.toMutableList().apply(builder) },
            resolveCanPop = { backStack.size > 1 },
            resolveGuardRunner = { guardRunner },
            backDispatcher = backDispatcher,
            events = NavigationEventSink { event -> events += event },
            onDeferred = { attempted, _ -> deferrals += attempted },
            onMoved = { moves++ },
        )
    }

    @Test
    fun `root cannot be popped`() {
        val harness = Harness(listOf(Root))

        assertFalse(harness.navigator.pop())
        assertEquals(listOf(Root), harness.backStack)
    }

    @Test
    fun `push and pop update stack`() {
        val harness = Harness(listOf(Root))

        harness.navigator.push(Details)
        assertEquals(listOf(Root, Details), harness.backStack)

        assertTrue(harness.navigator.pop())
        assertEquals(listOf(Root), harness.backStack)
    }

    @Test
    fun `navigate reuses matching destination and replace all is atomic`() {
        val harness = Harness(listOf(Root))
        harness.navigator.push(Details)
        harness.navigator.push(Edit)

        harness.navigator.navigate(Details)
        assertEquals(listOf(Root, Details), harness.backStack)

        harness.navigator.replaceAll(listOf(Root, Edit))
        assertEquals(listOf(Root, Edit), harness.backStack)
    }

    @Test
    fun `push does not touch stack when guard refuses`() {
        val harness = Harness(listOf(Root), NavigationGuardRunnerImpl(listOf(rejecting(Details))))

        harness.navigator.push(Details)

        assertEquals(listOf(Root), harness.backStack)
    }

    @Test
    fun `navigate does not touch stack when guard refuses`() {
        val harness = Harness(listOf(Root), NavigationGuardRunnerImpl(listOf(rejecting(Details))))

        harness.navigator.navigate(Details)

        assertEquals(listOf(Root), harness.backStack)
    }

    @Test
    fun `replace does not touch stack when guard refuses`() {
        val harness = Harness(listOf(Root), NavigationGuardRunnerImpl(listOf(rejecting(Details))))

        harness.navigator.replace(Details)

        assertEquals(listOf(Root), harness.backStack)
    }

    @Test
    fun `replace all is guarded on every route not only its last`() {
        // The per-command runner resolved `routes.last()` alone, so a deep link's intermediate
        // routes reached the stack unguarded.
        val harness = Harness(listOf(Root), NavigationGuardRunnerImpl(listOf(rejecting(Details))))

        harness.navigator.replaceAll(listOf(Root, Details, Edit))

        assertEquals(listOf(Root), harness.backStack)
    }

    @Test
    fun `build stack is guarded like every other command`() {
        // Previously the one public way into the stack that never consulted a guard.
        val harness = Harness(listOf(Root), NavigationGuardRunnerImpl(listOf(rejecting(Details))))

        harness.navigator.buildStack { add(Details) }

        assertEquals(listOf(Root), harness.backStack)
    }

    @Test
    fun `a pop can be refused by a guard`() {
        val guard = NavigationGuard { old, new ->
            if (old.contains(Edit) && !new.contains(Edit)) {
                GuardVerdict.Resolved(old, Denied("unsaved changes"))
            } else {
                GuardVerdict.Resolved(new)
            }
        }
        val harness = Harness(listOf(Root, Edit), NavigationGuardRunnerImpl(listOf(guard)))

        harness.navigator.pop()

        assertEquals(listOf(Root, Edit), harness.backStack)
    }

    @Test
    fun `push substitutes the redirect target`() {
        val harness = Harness(
            listOf(Root),
            NavigationGuardRunnerImpl(listOf(redirecting(from = Details, to = SignIn))),
        )

        harness.navigator.push(Details)

        assertEquals(listOf(Root, SignIn), harness.backStack)
    }

    @Test
    fun `replace all substitutes a redirect target wherever it sits`() {
        val harness = Harness(
            listOf(Root),
            NavigationGuardRunnerImpl(listOf(redirecting(from = Details, to = SignIn))),
        )

        harness.navigator.replaceAll(listOf(Root, Details, Edit))

        assertEquals(listOf(Root, SignIn, Edit), harness.backStack)
    }

    @Test
    fun `a refused stack is reported to the event sink`() {
        val harness = Harness(listOf(Root), NavigationGuardRunnerImpl(listOf(rejecting(Details))))

        harness.navigator.push(Details)

        assertEquals<List<NavigationEvent>>(
            listOf(
                NavigationEvent.Blocked(
                    attempted = listOf(Root, Details).toImmutableList(),
                    applied = listOf<Route>(Root).toImmutableList(),
                    reason = Denied("denied"),
                ),
            ),
            harness.events,
        )
    }

    @Test
    fun `a rewritten stack is not reported as the push that was asked for`() {
        val harness = Harness(
            listOf(Root),
            NavigationGuardRunnerImpl(listOf(redirecting(from = Details, to = SignIn))),
        )

        harness.navigator.push(Details)

        assertEquals<List<NavigationEvent>>(
            listOf(
                NavigationEvent.Blocked(
                    attempted = listOf(Root, Details).toImmutableList(),
                    applied = listOf<Route>(Root, SignIn).toImmutableList(),
                    reason = null,
                ),
            ),
            harness.events,
        )
    }

    @Test
    fun `a programmatic pop goes through the same back dispatcher as the gesture`() {
        // Previously only the host's gesture consulted the dispatcher, so an in-app back button
        // calling pop() bypassed every screen that had registered an interceptor.
        val harness = Harness(listOf(Root, Edit))
        var didIntercept = false
        harness.backDispatcher.register(
            BackCallback {
                didIntercept = true
                true
            },
        )

        assertTrue(harness.navigator.pop())

        assertTrue(didIntercept)
        assertEquals(listOf(Root, Edit), harness.backStack)
    }

    @Test
    fun `pop back to is a jump and does not consult interceptors`() {
        val harness = Harness(listOf(Root, Details, Edit))
        harness.backDispatcher.register(BackCallback { true })

        assertTrue(harness.navigator.popBackTo { route -> route == Root })

        assertEquals(listOf(Root), harness.backStack)
    }

    @Test
    fun `an interceptor that pops from inside its own handler is not dispatched to again`() {
        val harness = Harness(listOf(Root, Edit))
        harness.backDispatcher.register(
            BackCallback {
                harness.navigator.pop()
                true
            },
        )

        harness.navigator.pop()

        assertEquals(listOf(Root), harness.backStack)
    }

    @Test
    fun `a command reports what actually happened to its caller`() {
        val applied = Harness(listOf(Root)).navigator.push(Details)
        val rewritten = Harness(
            listOf(Root),
            NavigationGuardRunnerImpl(listOf(redirecting(from = Details, to = SignIn))),
        ).navigator.push(Details)
        val refused = Harness(listOf(Root), NavigationGuardRunnerImpl(listOf(rejecting(Details))))
            .navigator.push(Details)

        assertEquals(NavigationOutcome.Applied(listOf<Route>(Root, Details).toImmutableList()), applied)
        assertEquals(
            NavigationOutcome.Rewritten(listOf<Route>(Root, SignIn).toImmutableList(), null),
            rewritten,
        )
        assertEquals(
            NavigationOutcome.Rewritten(listOf<Route>(Root).toImmutableList(), Denied("denied")),
            refused,
        )
    }

    @Test
    fun `a deferred command says so and shows what exists meanwhile`() {
        val harness = Harness(listOf(Root), NavigationGuardRunnerImpl(listOf(deferringOnDetails)))

        val outcome = harness.navigator.push(Details)

        assertEquals(NavigationOutcome.Deferred(listOf<Route>(Root).toImmutableList()), outcome)
        assertEquals(listOf(Root), harness.backStack)
    }

    @Test
    fun `a push is reported to the event sink`() {
        val harness = Harness(listOf(Root))

        harness.navigator.push(Details)

        assertEquals<List<NavigationEvent>>(listOf(NavigationEvent.Push(Root, Details)), harness.events)
    }

    @Test
    fun `pop back to reports a refused jump as no movement`() {
        // It used to answer "a match was found", so a screen reported leaving while it stayed.
        val harness = Harness(listOf(Root, Details, Edit), NavigationGuardRunnerImpl(listOf(keepingEdit())))

        assertFalse(harness.navigator.popBackTo { route -> route == Root })

        assertEquals(listOf(Root, Details, Edit), harness.backStack)
    }

    @Test
    fun `pop back to the route already on top is no movement`() {
        val harness = Harness(listOf(Root, Details))

        assertFalse(harness.navigator.popBackTo { route -> route == Details })
        assertFalse(harness.navigator.popBackTo { route -> route == Edit })
    }

    @Test
    fun `a refused pop is reported as no movement`() {
        val harness = Harness(listOf(Root, Edit), NavigationGuardRunnerImpl(listOf(keepingEdit())))

        assertFalse(harness.navigator.pop())
    }

    @Test
    fun `a deferral is handed on with the stack its command attempted`() {
        // The navigator cannot await it; dropping it here meant the host never saw it at all,
        // because the stack it was handed was only the `meanwhile`.
        val harness = Harness(listOf(Root), NavigationGuardRunnerImpl(listOf(deferringOnDetails)))

        harness.navigator.push(Details)

        assertEquals(listOf(listOf<Route>(Root, Details)), harness.deferrals)
    }

    @Test
    fun `only a command that changes the stack is reported as movement`() {
        val harness = Harness(listOf(Root), NavigationGuardRunnerImpl(listOf(rejecting(Edit))))

        harness.navigator.push(Edit)
        harness.navigator.pop()
        assertEquals(0, harness.moves)

        harness.navigator.push(Details)
        harness.navigator.pop()
        assertEquals(2, harness.moves)
    }

    /** Refuses any transition that would take [Edit] off the stack. */
    private fun keepingEdit(): NavigationGuard {
        return NavigationGuard { old, new ->
            if (old.contains(Edit) && !new.contains(Edit)) {
                GuardVerdict.Resolved(old, Denied("unsaved changes"))
            } else {
                GuardVerdict.Resolved(new)
            }
        }
    }
}
