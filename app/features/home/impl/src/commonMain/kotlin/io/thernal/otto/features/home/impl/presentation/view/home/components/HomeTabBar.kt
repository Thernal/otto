package io.thernal.otto.features.home.impl.presentation.view.home.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import otto.features.home.impl.generated.resources.Res
import otto.features.home.impl.generated.resources.home_tab_numbers
import otto.features.home.impl.generated.resources.home_tab_otto
import otto.features.home.impl.generated.resources.home_tab_projects
import otto.features.home.impl.generated.resources.home_tab_waiting
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.Gauge
import com.composables.icons.lucide.Layers
import com.composables.icons.lucide.Lucide
import io.thernal.otto.core.designsystem.components.ot.OtIcon
import io.thernal.otto.core.designsystem.components.ot.OtPlace
import io.thernal.otto.core.designsystem.components.ot.OtTabBar
import io.thernal.otto.core.designsystem.components.ot.OttoMark
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.features.home.impl.presentation.view.home.model.HomeTab
import org.jetbrains.compose.resources.stringResource

/** The four places at the bottom; Waiting carries how many things wait, orange while one asks. */
@Composable
internal fun HomeTabBar(
    tab: HomeTab,
    waiting: Int,
    asks: Int,
    onSelect: (HomeTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val size = OtTheme.metrics.iconLg
    OtTabBar(
        places = listOf(
            OtPlace(
                label = stringResource(Res.string.home_tab_otto),
                icon = { isCurrent -> OttoMark(size = size, dim = !isCurrent) },
                isCurrent = tab == HomeTab.Otto,
                onClick = { onSelect(HomeTab.Otto) },
            ),
            OtPlace(
                label = stringResource(Res.string.home_tab_waiting),
                icon = { isCurrent -> PlaceIcon(icon = Lucide.CircleCheck, isCurrent = isCurrent) },
                isCurrent = tab == HomeTab.Waiting,
                onClick = { onSelect(HomeTab.Waiting) },
                count = waiting,
                isHot = asks > 0,
            ),
            OtPlace(
                label = stringResource(Res.string.home_tab_projects),
                icon = { isCurrent -> PlaceIcon(icon = Lucide.Layers, isCurrent = isCurrent) },
                isCurrent = tab == HomeTab.Projects,
                onClick = { onSelect(HomeTab.Projects) },
            ),
            OtPlace(
                label = stringResource(Res.string.home_tab_numbers),
                icon = { isCurrent -> PlaceIcon(icon = Lucide.Gauge, isCurrent = isCurrent) },
                isCurrent = tab == HomeTab.Numbers,
                onClick = { onSelect(HomeTab.Numbers) },
            ),
        ),
        modifier = modifier,
    )
}

@Composable
private fun PlaceIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    isCurrent: Boolean,
) {
    val colors = OtTheme.colors
    OtIcon(
        icon = icon,
        tint = if (isCurrent) {
            colors.content01
        } else {
            colors.content05
        },
        size = OtTheme.metrics.iconLg,
    )
}

@DsPreview
@Composable
private fun Preview() {
    HomeTabBar(tab = HomeTab.Projects, waiting = 3, asks = 1, onSelect = {})
}
