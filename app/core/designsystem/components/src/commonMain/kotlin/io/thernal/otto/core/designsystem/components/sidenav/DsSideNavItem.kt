package io.thernal.otto.core.designsystem.components.sidenav

import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.LayoutDashboard
import com.composables.icons.lucide.Lucide
import io.thernal.otto.core.designsystem.components.badge.DsBadge
import io.thernal.otto.core.designsystem.components.badge.DsBadgeTone
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.components.modifier.pressable
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.dimension.withFontScale
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * One destination of a [DsSideNav]: a pill row 48 dp high with its [icon] and [text], the chosen one on the
 * indicator colour. With [badgeCount] a badge sits at the row's end, in [badgeTone] (attention when it needs you,
 * quiet for unread; [badgeDescription] is what a screen reader hears with it). A hover shows [tooltip] (the name and
 * its key), and over the badge [badgeTooltip] (what it counts) in its place. As a rail's item ([isRail]) it is the
 * [icon] alone on a round 48 dp key, the badge a dot at its corner; [text] is then what a screen reader says.
 */
@Composable
fun DsSideNavItem(
    text: String,
    icon: ImageVector,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badgeCount: Int? = null,
    badgeTone: DsBadgeTone = DsBadgeTone.Quiet,
    badgeDescription: String? = null,
    tooltip: String? = null,
    badgeTooltip: String? = null,
    isRail: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    val typography = DsTheme.typography
    val interactionSource = remember { MutableInteractionSource() }
    val badgeSource = remember { MutableInteractionSource() }
    val isBadgeHovered by badgeSource.collectIsHoveredAsState()
    val tip = if (isBadgeHovered) {
        badgeTooltip ?: tooltip
    } else {
        tooltip
    }
    val inset = if (isRail) {
        0.dp
    } else {
        DsTheme.space.space12
    }
    val container = if (isSelected) {
        scheme.secondaryContainer
    } else {
        scheme.surfaceContainer.copy(alpha = 0f)
    }
    val ink = if (isSelected) {
        scheme.onSecondaryContainer
    } else {
        scheme.onSurfaceVariant
    }

    DsSideNavTip(text = tip, modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(DsTheme.frame.key.withFontScale())
                .clip(DsTheme.rounding.radiusPill)
                .background(container)
                .semantics {
                    selected = isSelected
                    if (isRail) {
                        contentDescription = text
                    }
                }
                .pressable(onPress = onClick, interactionSource = interactionSource, role = Role.Tab)
                .padding(horizontal = inset),
            horizontalArrangement = if (isRail) {
                Arrangement.Center
            } else {
                Arrangement.spacedBy(DsTheme.space.space12)
            },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (isRail) {
                Box(contentAlignment = Alignment.Center) {
                    DsIcon(icon = icon, contentDescription = null, size = DsTheme.size.iconLg, tint = ink)
                    if (badgeCount != null) {
                        DsBadge(
                            tone = badgeTone,
                            contentDescription = badgeDescription,
                            modifier = Modifier.align(Alignment.TopEnd).offset(x = DOT_INSET, y = -DOT_INSET),
                        )
                    }
                }
                return@Row
            }
            DsIcon(icon = icon, contentDescription = null, size = DsTheme.size.iconLg, tint = ink)
            DsText(
                text = text,
                modifier = Modifier.weight(1f),
                style = typography.label.copy(fontWeight = typography.weights.medium),
                color = ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (badgeCount != null) {
                DsBadge(
                    count = badgeCount,
                    contentDescription = badgeDescription,
                    tone = badgeTone,
                    modifier = Modifier.hoverable(badgeSource),
                )
            }
        }
    }
}

private val DOT_INSET = 3.dp

@DsPreview
@Composable
private fun Preview() {
    DsSideNavItem(
        text = "Home",
        icon = Lucide.LayoutDashboard,
        isSelected = true,
        onClick = {},
        badgeCount = 120,
        badgeTone = DsBadgeTone.Attention,
    )
}
