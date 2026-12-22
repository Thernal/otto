package io.thernal.otto.core.navigation.impl.domain.guard

import io.thernal.otto.core.navigation.api.presentation.guard.GuardVerdict
import io.thernal.otto.core.navigation.api.presentation.guard.NavigationGuard
import io.thernal.otto.core.navigation.api.presentation.guard.NavigationGuardRunner
import io.thernal.otto.core.navigation.api.presentation.model.Route
import kotlinx.collections.immutable.ImmutableList
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.merge

/**
 * Folds every guard over the proposed stack and repeats until it stops changing, so a route a guard
 * introduced is guarded like any other. A malformed verdict fails loudly rather than being silently
 * repaired: it would corrupt navigation for every other feature.
 */
class NavigationGuardRunnerImpl(private val guards: List<NavigationGuard>) : NavigationGuardRunner {

    // Built once rather than per collector: the merge is over a fixed list.
    override val invalidations: Flow<Unit> = guards.map { guard -> guard.invalidations }.merge()

    override fun extendedWith(guards: ImmutableList<NavigationGuard>): NavigationGuardRunner {
        if (guards.isEmpty()) {
            return this
        }
        return NavigationGuardRunnerImpl(this.guards + guards)
    }

    override fun resolve(
        old: ImmutableList<Route>,
        new: ImmutableList<Route>,
    ): GuardVerdict.Resolved {
        return when (val verdict = resolveDeferrable(old = old, new = new)) {
            is GuardVerdict.Resolved -> verdict
            is GuardVerdict.Deferred -> GuardVerdict.Resolved(stack = verdict.meanwhile)
        }
    }

    override fun resolveDeferrable(
        old: ImmutableList<Route>,
        new: ImmutableList<Route>,
    ): GuardVerdict {
        if (guards.isEmpty()) {
            return GuardVerdict.Resolved(new)
        }
        var resolved = GuardVerdict.Resolved(new)
        repeat(MAX_ROUNDS) {
            // A round settles when no guard rewrote anything, not when it ends where it started:
            // two guards that undo each other leave a stack the first would reject again.
            when (val round = runRound(old = old, start = resolved)) {
                null -> return resolved
                is GuardVerdict.Deferred -> return round
                is GuardVerdict.Resolved -> resolved = round
            }
        }
        error(
            "Navigation guards did not settle after $MAX_ROUNDS rounds; two of " +
                "${guards.joinToString { guard -> guard.typeName() }} rewrite each other's stack.",
        )
    }

    /** Every guard once over [start]: the first deferral, the rewritten stack, or `null` when none rewrote it. */
    private fun runRound(
        old: ImmutableList<Route>,
        start: GuardVerdict.Resolved,
    ): GuardVerdict? {
        var current = start.stack
        var reason = start.reason
        var didRewrite = false
        guards.forEach { guard ->
            when (val verdict = guard.evaluate(old = old, new = current)) {
                is GuardVerdict.Deferred -> {
                    guard.requireWellFormed(proposed = current, candidate = verdict.meanwhile)
                    return verdict
                }

                is GuardVerdict.Resolved -> if (verdict.stack != current) {
                    guard.requireWellFormed(proposed = current, candidate = verdict.stack)
                    reason = verdict.reason ?: reason
                    current = verdict.stack
                    didRewrite = true
                }
            }
        }
        if (!didRewrite) {
            return null
        }
        return GuardVerdict.Resolved(stack = current, reason = reason)
    }
}

private fun NavigationGuard.requireWellFormed(
    proposed: ImmutableList<Route>,
    candidate: ImmutableList<Route>,
) {
    if (candidate.isEmpty() && proposed.isNotEmpty()) {
        error("${typeName()} emptied the back stack; a guard may refuse a stack, never leave none.")
    }
    val keptInProposed = proposed.filter { route -> route in candidate }
    val keptInCandidate = candidate.filter { route -> route in proposed }
    if (keptInProposed != keptInCandidate) {
        error("${typeName()} reordered the routes it kept; a guard may drop and insert, not reorder.")
    }
    val hasNewDuplicate = candidate.size != candidate.distinct().size &&
        proposed.size == proposed.distinct().size
    if (hasNewDuplicate) {
        error("${typeName()} returned a stack with a duplicate route: $candidate")
    }
}

private fun Any.typeName(): String {
    return this::class.simpleName ?: toString()
}

/** Bounds the fixpoint: reaching this many rounds is a bug in the guards, not a stack. */
private const val MAX_ROUNDS = 8
