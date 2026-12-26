package io.thernal.otto.core.designsystem.components.ot

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Lucide
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.core.designsystem.foundation.ot.OtType

/** Rows that belong together on one raised surface, their [title] over it: what a page of choices is made of. */
@Composable
fun OtGroup(
    modifier: Modifier = Modifier,
    title: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = OtTheme.colors
    val shape = RoundedCornerShape(OtTheme.metrics.radiusLg)
    Column(modifier = modifier) {
        if (title != null) {
            OtHeading(
                text = title,
                modifier = Modifier.padding(start = OtSpace.s12, end = OtSpace.s12, bottom = OtSpace.s8),
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(color = colors.background03, shape = shape)
                .border(width = Hairline, color = colors.border01, shape = shape),
            content = content,
        )
    }
}

/**
 * A row of an [OtGroup]: its glyph on a tile, the title over a quiet [line], and at its end the [value] it has with a
 * chevron while a tap opens its choices ([isOpening]), or keys of its own ([end]). [mark] stands on the tile in the
 * glyph's place, for what has none. [isFirst] has no rule over it;
 * [isDanger] is what is not taken back.
 */
@Composable
fun OtGroupRow(
    title: String,
    icon: ImageVector?,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    mark: (@Composable () -> Unit)? = null,
    line: String? = null,
    value: String? = null,
    isFirst: Boolean = false,
    isOpening: Boolean = false,
    isStale: Boolean = false,
    isDanger: Boolean = false,
    end: (@Composable RowScope.() -> Unit)? = null,
) {
    val colors = OtTheme.colors
    val type = OtTheme.type
    val interaction = remember { MutableInteractionSource() }
    val isPressed by interaction.collectIsPressedAsState()
    val rule = colors.border01
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(
                if (isPressed) {
                    colors.overlay04
                } else {
                    Color.Transparent
                },
            )
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interaction,
                        indication = null,
                        role = Role.Button,
                        onClick = onClick,
                    )
                } else {
                    Modifier
                },
            )
            .drawBehind {
                if (!isFirst) {
                    // From the titles on, so that the glyphs stand as one column.
                    drawLine(
                        color = rule,
                        start = Offset(x = RuleStart.toPx(), y = 0f),
                        end = Offset(x = size.width, y = 0f),
                        strokeWidth = Hairline.toPx(),
                    )
                }
            }
            .defaultMinSize(minHeight = RowLeast)
            .padding(horizontal = OtSpace.s12, vertical = OtSpace.s8),
        horizontalArrangement = Arrangement.spacedBy(OtSpace.s12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(TileSize)
                .background(
                    color = if (isDanger) {
                        colors.dangerText.copy(alpha = DANGER_TILE)
                    } else {
                        colors.overlay06
                    },
                    shape = RoundedCornerShape(OtTheme.metrics.radiusMd),
                ),
            contentAlignment = Alignment.Center,
        ) {
            mark?.invoke()
            if (icon != null) {
                OtIcon(
                    icon = icon,
                    tint = when {
                        isDanger -> colors.dangerText
                        isStale -> colors.content05
                        else -> colors.content02
                    },
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            OtText(
                text = title,
                style = type.body.copy(
                    color = when {
                        isDanger -> colors.dangerText
                        isStale -> colors.content04
                        else -> colors.content01
                    },
                    fontWeight = OtType.Medium,
                ),
            )
            if (!line.isNullOrBlank()) {
                OtText(text = line, style = type.small.copy(color = colors.content05), maxLines = 2)
            }
        }
        if (value != null) {
            OtText(
                text = value,
                style = type.body.copy(color = colors.content04),
                modifier = Modifier.widthIn(max = ValueMost),
            )
        }
        end?.invoke(this)
        if (isOpening) {
            OtIcon(icon = Lucide.ChevronRight, tint = colors.content05)
        }
    }
}

private val RowLeast = 56.dp

/** How much of the danger colour is under its icon. */
private const val DANGER_TILE = 0.14f

private val TileSize = 32.dp
private val ValueMost = 168.dp

/** Where a row's title begins: its side, the tile and the gap after it. */
private val RuleStart = OtSpace.s12 + TileSize + OtSpace.s12
