package io.thernal.otto.core.navigation.api.presentation.model

import androidx.compose.runtime.Immutable
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavEntryDecorator
import androidx.navigation3.scene.SceneStrategy
import io.thernal.otto.core.navigation.api.presentation.guard.NavigationGuard
import io.thernal.otto.core.navigation.api.presentation.host.BottomSheetContainer
import io.thernal.otto.core.navigation.api.presentation.transition.NavTransitionScope
import io.thernal.otto.core.navigation.api.presentation.transition.PredictiveNavTransitionScope
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/**
 * Controlled like a `TextField`: the caller owns [backStack] and hears every command through
 * [onBackStackChange], which must be a **plain setter** — the host writes its guard corrections back
 * through it. The host builds its `Navigator` over the pair.
 */
@Immutable
data class NavigationHostParams<R : Route>(
    val backStack: ImmutableList<R>,
    val onBackStackChange: (ImmutableList<R>) -> Unit,
    val transitionSpec: NavTransitionScope<R>? = null,
    val popTransitionSpec: NavTransitionScope<R>? = null,
    val predictivePopTransitionSpec: PredictiveNavTransitionScope<R>? = null,
    val decorators: ImmutableList<NavEntryDecorator<R>> = persistentListOf(),
    val sceneStrategies: ImmutableList<SceneStrategy<R>> = persistentListOf(),
    /** Where this host's bottom sheets are drawn — a `val`, since these params are memoized. */
    val bottomSheetContainer: BottomSheetContainer? = null,
    /**
     * Guards that apply to this host's stack only, on top of the application-wide ones — a wizard's
     * internal rules, or a guard whose dependencies live in a scope the app graph cannot reach.
     */
    val guards: ImmutableList<NavigationGuard> = persistentListOf(),
    val fallback: ((R) -> NavEntry<R>)? = null,
)
