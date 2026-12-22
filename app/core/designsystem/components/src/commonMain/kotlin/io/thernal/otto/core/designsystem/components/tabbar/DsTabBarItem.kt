package io.thernal.otto.core.designsystem.components.tabbar

import androidx.compose.material3.BadgedBox
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import com.composables.icons.lucide.ListChecks
import com.composables.icons.lucide.Lucide
import io.thernal.otto.core.designsystem.components.badge.DsBadge
import io.thernal.otto.core.designsystem.components.badge.DsBadgeTone
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * One destination of a [DsTabBar]: [icon] over [text], the chosen one on Material's indicator pill. [hasBadge] puts
 * the small badge on the icon — a dot, or with [badgeCount] a count (99+ past 99), in [badgeTone]: attention when it needs you, quiet for unread, never red; a screen reader hears [badgeDescription] with it.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun DsTabBarItem(
    text: String,
    icon: ImageVector,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    hasBadge: Boolean = false,
    badgeDescription: String? = null,
    badgeCount: Int? = null,
    badgeTone: DsBadgeTone = DsBadgeTone.Quiet,
) {
    val typography = DsTheme.typography

    ShortNavigationBarItem(
        selected = isSelected,
        onClick = onClick,
        icon = {
            BadgedBox(
                badge = {
                    if (hasBadge || badgeCount != null) {
                        DsBadge(count = badgeCount, contentDescription = badgeDescription, tone = badgeTone)
                    }
                },
            ) {
                DsIcon(
                    icon = icon,
                    contentDescription = null,
                    size = DsTheme.size.iconLg,
                    tint = LocalContentColor.current,
                )
            }
        },
        modifier = modifier,
        label = {
            DsText(
                text = text,
                style = typography.caption.copy(fontWeight = typography.weights.medium),
                color = LocalContentColor.current,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
    )
}

@DsPreview
@Composable
private fun Preview() {
    DsTabBar {
        DsTabBarItem(text = "Tasks", icon = Lucide.ListChecks, isSelected = true, onClick = {}, hasBadge = true)
    }
}
