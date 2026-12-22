package io.thernal.otto.core.designsystem.components.managerline

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Sparkles
import io.thernal.otto.core.designsystem.components.badge.DsBadge
import io.thernal.otto.core.designsystem.components.badge.DsBadgeTone
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.components.modifier.pressable
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsAccentsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * A manager in the list of managers: Otto's sparkles in a round mark whose corner dot is filled while its computer is
 * [isReachable] and a ring when not, its [name], under it its [detail] — the computer and the last word — and
 * [waiting] as an amber count ([waitingDescription] says it). [isCurrent] marks the one the chat is with; an
 * unreachable one fades but can still be chosen.
 */
@Composable
fun DsManagerLine(
    name: String,
    detail: String,
    isReachable: Boolean,
    onPress: () -> Unit,
    modifier: Modifier = Modifier,
    waiting: Int = 0,
    waitingDescription: String? = null,
    isCurrent: Boolean = false,
) {
    val colors = DsTheme.colors
    val space = DsTheme.space
    val scheme = MaterialTheme.colorScheme
    val ink = if (isCurrent) {
        scheme.onSecondaryContainer
    } else {
        colors.content01
    }
    val faded = if (isReachable) {
        1f
    } else {
        FADED
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(DsTheme.rounding.radiusSm)
            .background(
                if (isCurrent) {
                    scheme.secondaryContainer
                } else {
                    Color.Transparent
                },
            )
            .pressable(
                onPress = onPress,
                interactionSource = remember { MutableInteractionSource() },
                label = null,
                role = Role.Button,
            )
            .semantics { selected = isCurrent }
            .defaultMinSize(minHeight = DsTheme.frame.rowAgentDesk)
            .padding(horizontal = space.space8, vertical = space.space4),
        horizontalArrangement = Arrangement.spacedBy(space.space12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ManagerMark(isReachable = isReachable, isCurrent = isCurrent, modifier = Modifier.alpha(faded))
        Column(modifier = Modifier.weight(1f).alpha(faded)) {
            DsText(
                text = name,
                style = DsTheme.typography.label.copy(fontWeight = DsTheme.typography.weights.medium),
                color = ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            DsText(
                text = detail,
                style = DsTheme.typography.caption,
                color = if (isCurrent) {
                    scheme.onSecondaryContainer
                } else {
                    colors.content02
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (waiting > 0) {
            DsBadge(count = waiting, contentDescription = waitingDescription, tone = DsBadgeTone.Attention)
        }
    }
}

/** Otto's sparkles in a round mark, and at its corner a dot: filled while the computer is reachable, a ring when not. */
@Composable
private fun ManagerMark(
    isReachable: Boolean,
    isCurrent: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = DsTheme.colors
    val scheme = MaterialTheme.colorScheme
    val pill = DsTheme.rounding.radiusPill
    val ring = DsTheme.borderWidth.focus

    Box(modifier = modifier.size(DsTheme.frame.keyDesk)) {
        Box(
            modifier = Modifier
                .size(DsTheme.frame.keyDesk)
                .background(
                    color = if (isCurrent) {
                        colors.background01
                    } else {
                        scheme.secondaryContainer
                    },
                    shape = pill,
                ),
            contentAlignment = Alignment.Center,
        ) {
            DsIcon(
                icon = Lucide.Sparkles,
                contentDescription = null,
                size = DsTheme.size.iconMd,
                tint = if (isCurrent) {
                    colors.content01
                } else {
                    scheme.onSecondaryContainer
                },
            )
        }
        // The dot sits on the mark's corner; a reachable one wears a ring of the page around it, as the design does.
        val dot = DsTheme.space.space8
        if (isReachable) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = ring, y = ring)
                    .size(dot + ring * 2)
                    .background(color = colors.background01, shape = pill)
                    .padding(ring)
                    .background(color = colors.content01, shape = pill),
            )
        } else {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(dot)
                    .background(color = colors.background01, shape = pill)
                    .border(width = ring, color = colors.content02, shape = pill),
            )
        }
    }
}

private const val FADED = 0.56f

@DsAccentsPreview
@Composable
private fun Preview() {
    Column {
        DsManagerLine(
            name = "Otto",
            detail = "Quiet Heron · Which Atlas agent should take it?",
            isReachable = true,
            onPress = {},
            waiting = 1,
            isCurrent = true,
        )
        DsManagerLine(
            name = "Otto",
            detail = "Slate Lynx · Figma fidelity: phase 2 pushed",
            isReachable = true,
            onPress = {},
        )
        DsManagerLine(name = "Otto", detail = "Copper Finch · Offline since 11:20", isReachable = false, onPress = {})
    }
}
