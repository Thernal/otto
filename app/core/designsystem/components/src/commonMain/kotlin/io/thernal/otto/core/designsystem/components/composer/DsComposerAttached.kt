package io.thernal.otto.core.designsystem.components.composer

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.File
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.X
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.components.modifier.pressable
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * Something put on the message, above the composer: a card with its [icon], [name] and [detail] (its size, how far it
 * has gone up, or that it did not go — [isFailed] draws that red), and a small ink disc at its corner that takes it off
 * ([removeDescription] says so).
 */
@Composable
fun DsComposerAttached(
    name: String,
    detail: String,
    onRemove: () -> Unit,
    removeDescription: String,
    modifier: Modifier = Modifier,
    icon: ImageVector = Lucide.File,
    isFailed: Boolean = false,
) {
    val colors = DsTheme.colors
    val space = DsTheme.space
    val corner = space.space6

    Box(modifier = modifier.padding(top = corner, end = corner)) {
        Row(
            modifier = Modifier
                .height(CARD)
                .widthIn(max = CARD_MAX)
                .background(color = colors.background03, shape = DsTheme.rounding.radiusMd)
                .padding(start = space.space12, end = space.space24),
            horizontalArrangement = Arrangement.spacedBy(space.space8),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DsIcon(icon = icon, contentDescription = null, size = DsTheme.size.iconMd, tint = colors.content02)
            Column {
                DsText(
                    text = name,
                    style = DsTheme.typography.label.copy(fontWeight = DsTheme.typography.weights.medium),
                    color = colors.content01,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                DsText(
                    text = detail,
                    style = DsTheme.typography.caption,
                    color = if (isFailed) {
                        colors.danger
                    } else {
                        colors.content02
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset(x = REMOVE_SHIFT, y = -REMOVE_SHIFT)
                .size(DsTheme.size.chip)
                .clip(DsTheme.rounding.radiusPill)
                .pressable(
                    onPress = onRemove,
                    interactionSource = remember { MutableInteractionSource() },
                    label = removeDescription,
                    role = Role.Button,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(REMOVE)
                    .border(
                        width = DsTheme.borderWidth.focus,
                        color = colors.background01,
                        shape = DsTheme.rounding.radiusPill,
                    )
                    .background(color = colors.content01, shape = DsTheme.rounding.radiusPill),
                contentAlignment = Alignment.Center,
            ) {
                DsIcon(
                    icon = Lucide.X,
                    contentDescription = null,
                    size = DsTheme.size.iconXs,
                    tint = colors.background01,
                )
            }
        }
    }
}

private val CARD = 64.dp
private val CARD_MAX = 240.dp
private val REMOVE = 22.dp

/** Moves the remove disc's touch area so the disc sits on the card's corner, as the design draws it. */
private val REMOVE_SHIFT = 9.dp

@DsPreview
@Composable
private fun Preview() {
    Row(horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space8)) {
        DsComposerAttached(name = "otto-crash.log", detail = "48 KB", onRemove = {}, removeDescription = "Remove")
        DsComposerAttached(
            name = "log.zip",
            detail = "Not sent",
            onRemove = {},
            removeDescription = "Remove",
            isFailed = true,
        )
    }
}
