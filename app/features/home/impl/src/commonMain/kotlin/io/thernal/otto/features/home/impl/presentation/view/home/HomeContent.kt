package io.thernal.otto.features.home.impl.presentation.view.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import io.thernal.otto.core.designsystem.components.page.DsPage
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.navigation.api.presentation.navigator.LocalNavigator
import io.thernal.otto.features.home.impl.presentation.view.home.components.HomeFrame
import io.thernal.otto.features.home.impl.presentation.view.home.components.HomePanes
import io.thernal.otto.features.home.impl.presentation.view.home.components.HomeTabBar
import io.thernal.otto.features.home.impl.presentation.view.home.contract.HomeIntent
import io.thernal.otto.features.home.impl.presentation.view.home.contract.HomeState
import io.thernal.otto.features.home.impl.presentation.view.home.mapper.toHomeTab

/** The places over their bar. */
@Composable
internal fun HomeContent(
    state: State<HomeState>,
    onIntent: (HomeIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Read before the tabs' host: inside it, LocalNavigator is the host's own.
    val outer = LocalNavigator.current
    val stack = remember(state) { derivedStateOf { state.value.stack } }
    val tab by remember(state) { derivedStateOf { state.value.stack.toHomeTab() } }

    DsPage(modifier = modifier) {
        HomeFrame(
            bar = { barModifier ->
                HomeTabBar(
                    tab = tab,
                    waiting = state.value.waiting,
                    asks = state.value.asks,
                    onSelect = { selected -> onIntent(HomeIntent.Select(selected)) },
                    modifier = barModifier,
                )
            },
        ) {
            HomePanes(
                stack = stack,
                outer = outer,
                onStackChange = { next -> onIntent(HomeIntent.ChangeStack(next)) },
                onRoute = { route -> onIntent(HomeIntent.Open(route)) },
            )
        }
    }
}

@DsPreview
@Composable
private fun Preview() {
    HomeContent(
        state = rememberUpdatedState(HomeState(waiting = 4, asks = 1)),
        onIntent = {},
    )
}
