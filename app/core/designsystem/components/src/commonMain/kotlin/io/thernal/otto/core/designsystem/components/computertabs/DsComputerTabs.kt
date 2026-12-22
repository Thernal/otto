package io.thernal.otto.core.designsystem.components.computertabs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.WifiOff
import io.thernal.otto.core.designsystem.components.badge.DsBadge
import io.thernal.otto.core.designsystem.components.badge.DsBadgeTone
import io.thernal.otto.core.designsystem.components.density.DsDensity
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.components.modifier.pressable
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsAccentsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/**
 * One pill per computer, the [selected] one filled; each says how many of its agents wait, and an offline computer
 * has the wifi-off mark. The row scrolls sideways when the names do not fit. A tab's press area is the touch floor
 * high, the pill drawn inside it.
 */
@Composable
fun DsComputerTabs(
    tabs: ImmutableList<DsComputerTab>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    density: DsDensity = DsDensity.Touch,
) {
    val space = DsTheme.space
    val isDesk = density == DsDensity.Desk

    Row(
        modifier = modifier
            .horizontalScroll(rememberScrollState())
            .padding(
                PaddingValues(
                    start = if (isDesk) {
                        space.space12
                    } else {
                        space.gutter
                    },
                    end = if (isDesk) {
                        space.space12
                    } else {
                        space.gutter
                    },
                    bottom = space.space4,
                ),
            ),
        horizontalArrangement = Arrangement.spacedBy(space.space8),
    ) {
        tabs.forEachIndexed { place, tab ->
            ComputerTab(tab = tab, isSelected = place == selected, onPress = { onSelect(place) }, density = density)
        }
    }
}

@Composable
private fun ComputerTab(
    tab: DsComputerTab,
    isSelected: Boolean,
    onPress: () -> Unit,
    density: DsDensity,
) {
    val colors = DsTheme.colors
    val typography = DsTheme.typography
    val space = DsTheme.space
    val isDesk = density == DsDensity.Desk
    val pill = DsTheme.rounding.radiusPill
    val ink = if (isSelected) {
        colors.content05
    } else {
        colors.content02
    }

    Box(
        modifier = Modifier
            .defaultMinSize(
                minHeight = if (isDesk) {
                    DsTheme.frame.keyDesk
                } else {
                    DsTheme.size.targetMin
                },
            )
            .clip(pill)
            .pressable(
                onPress = onPress,
                interactionSource = remember { MutableInteractionSource() },
                role = Role.Tab,
            )
            .semantics(mergeDescendants = true) {
                this.selected = isSelected
                contentDescription = tab.description
            },
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .height(
                    if (isDesk) {
                        TAB_DESK
                    } else {
                        TAB_TOUCH
                    },
                )
                .clip(pill)
                .then(
                    if (isSelected) {
                        Modifier.background(colors.interactive02)
                    } else {
                        Modifier.border(width = DsTheme.borderWidth.hairline, color = colors.border01, shape = pill)
                    },
                )
                .padding(horizontal = space.space12),
            horizontalArrangement = Arrangement.spacedBy(space.space6),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (tab.isOffline) {
                DsIcon(icon = Lucide.WifiOff, contentDescription = null, size = DsTheme.size.iconSm, tint = ink)
            }
            DsText(
                text = tab.name,
                style = if (isDesk) {
                    typography.caption
                } else {
                    typography.label
                }.let { style ->
                    if (isSelected) {
                        style.copy(fontWeight = typography.weights.medium)
                    } else {
                        style
                    }
                },
                color = ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (tab.waiting > 0) {
                if (isSelected) {
                    Box(
                        modifier = Modifier
                            .defaultMinSize(minWidth = DsTheme.frame.glyphSmall, minHeight = DsTheme.frame.glyphSmall)
                            .background(color = colors.content05, shape = pill)
                            .padding(horizontal = space.space4),
                        contentAlignment = Alignment.Center,
                    ) {
                        DsText(
                            text = tab.waiting.toString(),
                            style = typography.captionNum.copy(fontWeight = typography.weights.medium),
                            color = colors.attention,
                            maxLines = 1,
                        )
                    }
                } else {
                    DsBadge(count = tab.waiting, tone = DsBadgeTone.Attention)
                }
            }
        }
    }
}

private val TAB_TOUCH = 36.dp
private val TAB_DESK = 28.dp

@DsAccentsPreview
@Composable
private fun Preview() {
    DsComputerTabs(
        tabs = persistentListOf(
            DsComputerTab(name = "Quiet Heron", waiting = 3, isOffline = false, description = "Quiet Heron, 3 wait"),
            DsComputerTab(name = "Amber Otter", waiting = 1, isOffline = false, description = "Amber Otter, 1 waits"),
            DsComputerTab(name = "Slate Lynx", waiting = 0, isOffline = false, description = "Slate Lynx"),
            DsComputerTab(name = "Old Mac", waiting = 0, isOffline = true, description = "Old Mac, offline"),
        ),
        selected = 0,
        onSelect = {},
    )
}
