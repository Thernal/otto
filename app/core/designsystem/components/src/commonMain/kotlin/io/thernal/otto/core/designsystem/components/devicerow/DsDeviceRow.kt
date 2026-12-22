package io.thernal.otto.core.designsystem.components.devicerow

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Monitor
import com.composables.icons.lucide.Smartphone
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.components.modifier.pressable
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * A computer or a phone: its [icon], its [name], a line of [detail] (the platform, the model) and its [status] — online
 * or last seen — with a dot that is lit while it is [isOnline]. [mark] says what is special about it ("This phone",
 * "Otto runs here"). [note], when given, is a third line led by [noteIcon] — a computer's test phone. With [onClick] the
 * whole row is pressed.
 */
@Composable
fun DsDeviceRow(
    icon: ImageVector,
    name: String,
    detail: String,
    status: String,
    isOnline: Boolean,
    modifier: Modifier = Modifier,
    mark: String? = null,
    onClick: (() -> Unit)? = null,
    note: String? = null,
    noteIcon: ImageVector? = null,
) {
    val colors = DsTheme.colors
    val typography = DsTheme.typography
    val space = DsTheme.space
    val scheme = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }

    Row(
        modifier = modifier
            .then(
                if (onClick != null) {
                    Modifier.pressable(onPress = onClick, interactionSource = interactionSource)
                } else {
                    Modifier
                },
            )
            .defaultMinSize(minHeight = DsTheme.size.key)
            .padding(vertical = space.space8),
        horizontalArrangement = Arrangement.spacedBy(space.space12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(DsTheme.size.chip)
                .background(color = scheme.secondaryContainer, shape = CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            DsIcon(icon = icon, contentDescription = null, tint = scheme.onSecondaryContainer)
        }
        Column(modifier = Modifier.weight(1f)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(space.space8),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DsText(
                    text = name,
                    modifier = Modifier.weight(weight = 1f, fill = false),
                    style = typography.bodyLg,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (mark != null) {
                    DsText(text = mark, style = typography.caption, color = scheme.primary, maxLines = 1)
                }
            }
            DsText(
                text = detail,
                style = typography.body,
                color = colors.content02,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (note != null) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(space.space4),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (noteIcon != null) {
                        DsIcon(
                            icon = noteIcon,
                            contentDescription = null,
                            size = DsTheme.size.iconXs,
                            tint = colors.content02,
                        )
                    }
                    DsText(
                        text = note,
                        style = typography.caption,
                        color = colors.content02,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(space.space6),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(DsTheme.size.badgeDot)
                    .background(
                        color = if (isOnline) {
                            scheme.primary
                        } else {
                            colors.content02
                        },
                        shape = CircleShape,
                    ),
            )
            DsText(text = status, style = typography.caption, color = colors.content02, maxLines = 1)
        }
    }
}

@DsPreview
@Composable
private fun Preview() {
    Column {
        DsDeviceRow(
            icon = Lucide.Monitor,
            name = "Quiet Heron",
            detail = "macOS · build-box-01",
            status = "online",
            isOnline = true,
            mark = "Otto runs here",
            onClick = {},
        )
        DsDeviceRow(
            icon = Lucide.Smartphone,
            name = "Kitchen phone",
            detail = "Pixel 9",
            status = "3 h ago",
            isOnline = false,
            mark = "This phone",
        )
    }
}
