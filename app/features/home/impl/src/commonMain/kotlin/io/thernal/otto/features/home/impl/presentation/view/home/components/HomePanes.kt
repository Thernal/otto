package io.thernal.otto.features.home.impl.presentation.view.home.components

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.navigation3.runtime.NavEntry
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import io.thernal.otto.core.navigation.api.presentation.host.LocalHostViewModelStoreOwner
import io.thernal.otto.core.navigation.api.presentation.host.NavigationHost
import io.thernal.otto.core.navigation.api.presentation.host.navEntry
import io.thernal.otto.core.navigation.api.presentation.model.NavigationHostParams
import io.thernal.otto.core.navigation.api.presentation.model.Route
import io.thernal.otto.core.navigation.api.presentation.navigator.LocalNavigator
import io.thernal.otto.core.navigation.api.presentation.navigator.Navigator
import io.thernal.otto.core.navigation.api.presentation.transition.NavTransitionScope
import io.thernal.otto.core.navigation.api.presentation.transition.PredictiveNavTransitionScope
import io.thernal.otto.features.home.impl.presentation.navigation.HomeRoute
import io.thernal.otto.features.home.impl.presentation.view.numbers.NumbersView
import io.thernal.otto.features.home.impl.presentation.view.projects.ProjectsView
import io.thernal.otto.features.home.impl.presentation.view.waiting.WaitingView
import io.thernal.otto.features.otto.api.presentation.pane.OttoPane
import io.thernal.otto.features.otto.api.presentation.pane.OttoPaneParams
import io.thernal.otto.features.sessions.api.presentation.pane.ArchivePane
import io.thernal.otto.features.settings.api.presentation.pane.SettingsPane
import kotlinx.collections.immutable.ImmutableList

/**
 * The places' own host. What a place opens goes on [outer] — the app's host, above the bar — and its ViewModels live
 * with the home, so a place keeps its state while another is shown. [onRoute] shows the archive or the settings over
 * the place.
 */
@Composable
internal fun HomePanes(
    stack: State<ImmutableList<Route>>,
    outer: Navigator,
    onStackChange: (ImmutableList<Route>) -> Unit,
    onRoute: (HomeRoute) -> Unit,
    modifier: Modifier = Modifier,
) {
    NavigationHost(
        params = NavigationHostParams(
            backStack = stack.value,
            onBackStackChange = onStackChange,
            transitionSpec = FadeThrough,
            popTransitionSpec = FadeThrough,
            predictivePopTransitionSpec = PredictiveFadeThrough,
            fallback = Nothing,
        ),
        modifier = modifier,
    ) {
        navEntry<HomeRoute.Projects> {
            TabEntryScope(outer = outer) { ProjectsView(onArchive = { onRoute(HomeRoute.Archive) }) }
        }
        navEntry<HomeRoute.Otto> { TabEntryScope(outer = outer) { OttoPane(params = OttoPaneParams.Chat) } }
        navEntry<HomeRoute.Waiting> { TabEntryScope(outer = outer) { WaitingView() } }
        navEntry<HomeRoute.Numbers> {
            TabEntryScope(outer = outer) { NumbersView(onSettings = { onRoute(HomeRoute.Settings) }) }
        }
        navEntry<HomeRoute.Archive> { TabEntryScope(outer = outer) { ArchivePane() } }
        navEntry<HomeRoute.Settings> { TabEntryScope(outer = outer) { SettingsPane() } }
    }
}

/** The host's mount point — the home's entry — as the place's ViewModel owner, and the app's navigator. */
@Composable
private fun TabEntryScope(
    outer: Navigator,
    content: @Composable () -> Unit,
) {
    val owner = checkNotNull(LocalHostViewModelStoreOwner.current) { "A place is drawn inside the home's host" }

    CompositionLocalProvider(
        LocalViewModelStoreOwner provides owner,
        LocalNavigator provides outer,
        content = content,
    )
}

// Vals: NavigationHostParams is memoized by equality, so a lambda written inline is new every frame.
private val FadeThrough: NavTransitionScope<Route> = { fadeThrough() }
private val PredictiveFadeThrough: PredictiveNavTransitionScope<Route> = { _ -> fadeThrough() }

/** Material's fade through, for peers: the old tab fades out quickly, then the new one fades in as it settles. */
private fun fadeThrough(): ContentTransform {
    val motion = DsTheme.motion
    val enter = tween<Float>(durationMillis = motion.fadeIn, delayMillis = motion.fadeOut, easing = motion.enterEase)
    val exit = tween<Float>(durationMillis = motion.fadeOut, easing = motion.exitEase)
    val incoming = fadeIn(
        animationSpec = enter,
    ) + scaleIn(animationSpec = enter, initialScale = motion.fadeThroughScale)
    return incoming togetherWith fadeOut(animationSpec = exit)
}

/** A guard's rewrite on sign-out puts its own route here for the moment the app's host takes over. */
private val Nothing: (Route) -> NavEntry<Route> = { route -> NavEntry(key = route) {} }
