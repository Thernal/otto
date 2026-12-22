package io.thernal.otto.core.designsystem.components.computerline

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.WifiOff
import io.thernal.otto.core.designsystem.components.computertabs.DsComputerTab
import io.thernal.otto.core.designsystem.components.computertabs.DsComputerTabs
import io.thernal.otto.core.designsystem.components.density.DsDensity
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.components.loadmeter.DsLoadSegment
import io.thernal.otto.core.designsystem.components.loadmeter.DsLoadWeight
import io.thernal.otto.core.designsystem.components.modifier.pressable
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsAccentsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/**
 * The computers' row: a tab per computer when there are several ([DsComputerTabs]), fading at its end, and there the
 * shown computer's [load] — a label and a ring with the used number, which opens the load view — or, while the computer
 * is [offline], that line instead. Otto is its own tab of the app: the row has no key for it.
 */
@Composable
fun DsComputerLine(
    tabs: ImmutableList<DsComputerTab>,
    selected: Int,
    onSelect: (Int) -> Unit,
    offline: String?,
    load: DsComputerLoad?,
    onLoad: () -> Unit,
    modifier: Modifier = Modifier,
    density: DsDensity = DsDensity.Touch,
) {
    val colors = DsTheme.colors
    val typography = DsTheme.typography
    val space = DsTheme.space
    val isDesk = density == DsDensity.Desk
    val floor = if (isDesk) {
        DsTheme.frame.keyDesk
    } else {
        DsTheme.size.targetMin
    }
    val fade = space.space24

    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = floor)
            .padding(end = space.space12),
        horizontalArrangement = Arrangement.spacedBy(space.space4),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.weight(1f)) {
            if (tabs.size > 1) {
                DsComputerTabs(
                    tabs = tabs,
                    selected = selected,
                    onSelect = onSelect,
                    modifier = Modifier
                        .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                        .drawWithContent {
                            drawContent()
                            val width = fade.toPx()
                            drawRect(
                                brush = Brush.horizontalGradient(
                                    colors = listOf(Color.Black, Color.Transparent),
                                    startX = size.width - width,
                                    endX = size.width,
                                ),
                                blendMode = BlendMode.DstIn,
                            )
                        },
                    density = density,
                )
            }
        }
        if (offline != null) {
            Row(
                modifier = Modifier.defaultMinSize(minHeight = floor),
                horizontalArrangement = Arrangement.spacedBy(space.space6),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DsIcon(
                    icon = Lucide.WifiOff,
                    contentDescription = null,
                    size = DsTheme.size.iconSm,
                    tint = colors.content02,
                )
                DsText(
                    text = offline,
                    style = typography.caption,
                    color = colors.content02,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        } else if (load != null) {
            Row(
                modifier = Modifier
                    .defaultMinSize(minHeight = floor)
                    .clip(DsTheme.rounding.radiusSm)
                    .pressable(
                        onPress = onLoad,
                        interactionSource = remember { MutableInteractionSource() },
                        label = load.description,
                    )
                    .semantics(mergeDescendants = true) { contentDescription = load.description },
                horizontalArrangement = Arrangement.spacedBy(space.space6),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DsText(
                    text = load.label,
                    style = typography.caption,
                    color = colors.content02,
                    maxLines = 1,
                )
                LoadRing(
                    load = load,
                    side = if (isDesk) {
                        RING_DESK
                    } else {
                        RING_TOUCH
                    },
                    stroke = RING_STROKE,
                )
            }
        }
    }
}

private val RING_TOUCH = 32.dp
private val RING_DESK = 28.dp
private val RING_STROKE = 4.dp

@DsAccentsPreview
@Composable
private fun Preview() {
    val load = DsComputerLoad(
        used = 8,
        budget = 8,
        segments = persistentListOf(
            DsLoadSegment(points = 3, weight = DsLoadWeight.Heavy),
            DsLoadSegment(points = 3, weight = DsLoadWeight.Normal),
            DsLoadSegment(points = 2, weight = DsLoadWeight.Light),
        ),
        label = "Load",
        description = "Load on Quiet Heron: 8 of 8",
    )
    DsComputerLine(
        tabs = persistentListOf(
            DsComputerTab(name = "Quiet Heron", waiting = 3, isOffline = false, description = "Quiet Heron, 3 wait"),
            DsComputerTab(name = "Amber Otter", waiting = 1, isOffline = false, description = "Amber Otter, 1 waits"),
            DsComputerTab(name = "Slate Lynx", waiting = 0, isOffline = false, description = "Slate Lynx"),
        ),
        selected = 0,
        onSelect = {},
        offline = null,
        load = load,
        onLoad = {},
    )
}

@DsAccentsPreview
@Composable
private fun OfflinePreview() {
    DsComputerLine(
        tabs = persistentListOf(),
        selected = 0,
        onSelect = {},
        offline = "Offline since 14:10",
        load = null,
        onLoad = {},
    )
}
