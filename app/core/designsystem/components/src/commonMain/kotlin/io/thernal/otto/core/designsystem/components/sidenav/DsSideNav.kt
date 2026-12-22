package io.thernal.otto.core.designsystem.components.sidenav

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.LayoutDashboard
import com.composables.icons.lucide.ListChecks
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Settings
import io.thernal.otto.core.designsystem.components.badge.DsBadgeTone
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.dimension.withFontScale
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * The desktop's side navigation, 216 dp wide: a brand row (the [mark], one letter on a rounded square, and the
 * [brand] name; not an item), the [content] items from the top, and the [footer] items pushed to the bottom. As a
 * rail ([isRail]) it is [railWidth] wide and the brand row is the mark alone; its items are drawn as a rail's
 * (see [DsSideNavItem]'s `isRail`). [width] is the expanded width, 216 dp by default.
 */
@Composable
fun DsSideNav(
    brand: String,
    mark: String,
    modifier: Modifier = Modifier,
    isRail: Boolean = false,
    width: Dp = DsTheme.frame.sideNav,
    railWidth: Dp = RAIL,
    footer: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = DsTheme.colors
    val typography = DsTheme.typography
    val space = DsTheme.space

    Column(
        modifier = modifier
            .width(
                if (isRail) {
                    railWidth
                } else {
                    width
                },
            )
            .fillMaxHeight()
            .background(DsTheme.colors.background05)
            .padding(horizontal = space.space12, vertical = space.space8),
        verticalArrangement = Arrangement.spacedBy(space.space4),
    ) {
        Row(
            modifier = Modifier
                .height(DsTheme.frame.barTop.withFontScale())
                .then(
                    if (isRail) {
                        Modifier.fillMaxWidth()
                    } else {
                        Modifier.padding(horizontal = space.space12)
                    },
                )
                .semantics { heading() },
            horizontalArrangement = if (isRail) {
                Arrangement.Center
            } else {
                Arrangement.spacedBy(space.space10)
            },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(MARK)
                    .background(color = colors.interactive01, shape = DsTheme.rounding.radiusSm),
                contentAlignment = Alignment.Center,
            ) {
                DsText(
                    text = mark,
                    style = typography.heading.copy(fontWeight = typography.weights.bold),
                    color = colors.content01,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
            }
            if (!isRail) {
                DsText(
                    text = brand,
                    style = typography.heading,
                    color = colors.content01,
                    maxLines = 1,
                )
            }
        }
        content()
        if (footer != null) {
            Spacer(modifier = Modifier.weight(1f))
            footer()
        }
    }
}

private val MARK = 32.dp
private val RAIL = 72.dp

@DsPreview
@Composable
private fun Preview() {
    DsSideNav(
        brand = "Otto",
        mark = "O",
        footer = {
            DsSideNavItem(text = "Settings", icon = Lucide.Settings, isSelected = false, onClick = {})
        },
    ) {
        DsSideNavItem(
            text = "Home",
            icon = Lucide.LayoutDashboard,
            isSelected = true,
            onClick = {},
            badgeCount = 4,
            badgeTone = DsBadgeTone.Attention,
        )
        DsSideNavItem(text = "Tasks", icon = Lucide.ListChecks, isSelected = false, onClick = {})
    }
}
