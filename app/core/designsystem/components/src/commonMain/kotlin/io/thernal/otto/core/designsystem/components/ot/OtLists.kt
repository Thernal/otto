package io.thernal.otto.core.designsystem.components.ot

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.X
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.core.designsystem.foundation.ot.OtType

/**
 * `<ot-row>`: a glyph, a title with its time, a second line, and what stands at its end. One state glyph on a row, the
 * one that matters most; its menu opens on the right button or a long press ([onMenu]), never from a key of its own.
 * [isPicked] is a row chosen with others (with Shift or Command), lit in the accent. [rename] makes the title a field
 * where it stands.
 */
@Composable
fun OtRow(
    title: String,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    lead: (@Composable () -> Unit)? = null,
    line: String? = null,
    time: String? = null,
    end: (@Composable RowScope.() -> Unit)? = null,
    isSelected: Boolean = false,
    isMedium: Boolean = false,
    isMarked: Boolean = false,
    isPicked: Boolean = false,
    isTinted: Boolean = false,
    isStale: Boolean = false,
    isDone: Boolean = false,
    isMono: Boolean = false,
    tooltip: String? = null,
    onMenu: ((Offset) -> Unit)? = null,
    rename: OtRename? = null,
) {
    val colors = OtTheme.colors
    val metrics = OtTheme.metrics
    val type = OtTheme.type
    val isPhone = OtTheme.isPhone
    val interaction = remember { MutableInteractionSource() }
    val isHovered by interaction.collectIsHoveredAsState()
    val shape = RoundedCornerShape(metrics.radiusSm)
    val fill = when {
        isPicked -> colors.tint(color = colors.interactive01, percent = PICKED_PERCENT)
        isSelected -> colors.overlay06
        isTinted -> colors.tint(color = colors.interactive01, percent = TINT_PERCENT)
        isHovered && onClick != null -> colors.overlay04
        else -> Color.Transparent
    }
    val titleColor = if (isStale || isDone) {
        colors.content05
    } else {
        colors.content01
    }
    val quiet = if (isSelected) {
        colors.content02
    } else {
        colors.content05
    }
    val lineHeight = with(LocalDensity.current) { type.body.lineHeight.toDp() }
    OtTooltip(tooltip) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .clip(shape)
                .background(color = fill, shape = shape)
                .then(
                    if (isMarked || isPicked) {
                        Modifier.border(
                            width = Hairline,
                            color = if (isPicked) {
                                colors.interactive01
                            } else {
                                colors.border03
                            },
                            shape = shape,
                        )
                    } else {
                        Modifier
                    },
                )
                .hoverable(interaction)
                .otMenuGesture(onMenu)
                .then(
                    if (onClick != null || onMenu != null) {
                        Modifier.combinedClickable(
                            interactionSource = interaction,
                            indication = null,
                            role = Role.Button,
                            onLongClick = onMenu?.let { { it(Offset.Zero) } },
                            onClick = { onClick?.invoke() },
                        )
                    } else {
                        Modifier
                    },
                )
                .defaultMinSize(minHeight = metrics.row)
                .padding(
                    horizontal = OtSpace.s8,
                    vertical = if (isPhone) {
                        OtSpace.s10
                    } else {
                        OtSpace.s6
                    },
                ),
            horizontalArrangement = Arrangement.spacedBy(OtSpace.s8),
            verticalAlignment = Alignment.Top,
        ) {
            if (lead != null) {
                Box(
                    modifier = Modifier.size(width = metrics.iconLg, height = lineHeight),
                    contentAlignment = Alignment.Center,
                ) { lead() }
            }
            Column(Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(OtSpace.s8),
                ) {
                    val titleStyle = (
                        if (isMono) {
                            type.code.copy(
                                fontSize = type.small.fontSize,
                            )
                        } else {
                            type.body
                        }
                        ).copy(
                        color = titleColor,
                        fontWeight = if (isMedium) {
                            OtType.Medium
                        } else {
                            OtType.Regular
                        },
                        textDecoration = if (isDone) {
                            TextDecoration.LineThrough
                        } else {
                            null
                        },
                    )
                    if (rename != null) {
                        OtTitleEdit(title = title, rename = rename, style = titleStyle, modifier = Modifier.weight(1f))
                    } else {
                        OtText(
                            text = title,
                            style = titleStyle,
                            maxLines = if (isPhone) {
                                2
                            } else {
                                1
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (time != null) {
                        BasicText(
                            text = time,
                            style = type.small.copy(color = quiet, fontFeatureSettings = OtType.TABULAR),
                            maxLines = 1,
                        )
                    }
                }
                if (!line.isNullOrBlank()) {
                    OtText(
                        text = line,
                        style = type.small.copy(
                            color = if (isStale) {
                                colors.content05
                            } else {
                                quiet
                            },
                        ),
                        maxLines = if (isPhone) {
                            2
                        } else {
                            1
                        },
                    )
                }
            }
            if (end != null) {
                Row(
                    modifier = Modifier
                        .align(Alignment.CenterVertically)
                        .then(
                            if (isPhone) {
                                Modifier
                            } else {
                                // Keys come under the pointer: they lie over the row's edge, and the row stays as high.
                                Modifier.height(lineHeight).wrapContentHeight(unbounded = true)
                            },
                        ),
                    horizontalArrangement = Arrangement.spacedBy(OtSpace.s8),
                    verticalAlignment = Alignment.CenterVertically,
                    content = end,
                )
            }
        }
    }
}

/** A chevron that turns to say open. */
@Composable
fun OtChevron(
    isOpen: Boolean,
    modifier: Modifier = Modifier,
) {
    val angle by animateFloatAsState(
        targetValue = if (isOpen) {
            90f
        } else {
            0f
        },
        label = "chevron",
    )
    OtIcon(icon = Lucide.ChevronRight, modifier = modifier.rotate(angle), size = OtTheme.metrics.iconSm)
}

/**
 * `<ot-section>`: a part of a column that folds, its content sliding open and shut. Open ones with [fill] share the
 * column's height (the caller gives them `weight(1f)`); folded, [folded] says the most important thing in it by one
 * glyph. [headEnd] stands after the name.
 */
@Composable
fun OtSection(
    title: String,
    isOpen: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    fill: Boolean = true,
    folded: (@Composable () -> Unit)? = null,
    headEnd: (@Composable RowScope.() -> Unit)? = null,
    isTinted: Boolean = false,
    isMarked: Boolean = false,
    onMenu: ((Offset) -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = OtTheme.colors
    Column(
        modifier.then(
            if (isOpen && fill) {
                Modifier.heightIn(min = SECTION_MIN)
            } else {
                Modifier
            },
        ),
    ) {
        OtSectionHead(
            title = title,
            isOpen = isOpen,
            onToggle = onToggle,
            folded = folded,
            headEnd = headEnd,
            isMarked = isMarked,
            onMenu = onMenu,
        )
        AnimatedVisibility(
            visible = isOpen,
            modifier = if (fill) {
                Modifier.weight(1f)
            } else {
                Modifier
            },
            enter = expandVertically(animationSpec = tween(durationMillis = FOLD_MS)) +
                fadeIn(animationSpec = tween(durationMillis = FOLD_MS)),
            exit = shrinkVertically(animationSpec = tween(durationMillis = FOLD_MS)) +
                fadeOut(animationSpec = tween(durationMillis = FOLD_MS)),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (fill) {
                            Modifier.fillMaxHeight()
                        } else {
                            Modifier
                        },
                    )
                    .background(
                        if (isTinted) {
                            colors.tint(color = colors.interactive01, percent = TINT_PERCENT)
                        } else {
                            Color.Transparent
                        },
                    )
                    .padding(start = OtSpace.s8, end = OtSpace.s8, bottom = OtSpace.s8),
                content = content,
            )
        }
    }
}

/**
 * A section's head alone: the rule over it, the chevron, the name, the folded glyph, [headEnd]. For a column that lays
 * its sections out itself — their heights dragged, their folds animated.
 */
@Composable
fun OtSectionHead(
    title: String,
    isOpen: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    folded: (@Composable () -> Unit)? = null,
    headEnd: (@Composable RowScope.() -> Unit)? = null,
    isMarked: Boolean = false,
    onMenu: ((Offset) -> Unit)? = null,
) {
    val colors = OtTheme.colors
    val metrics = OtTheme.metrics
    val interaction = remember { MutableInteractionSource() }
    val isHovered by interaction.collectIsHoveredAsState()
    val shape = RoundedCornerShape(metrics.radiusSm)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .drawBehind {
                drawLine(
                    color = colors.border01,
                    start = Offset(x = 0f, y = 0f),
                    end = Offset(x = size.width, y = 0f),
                    strokeWidth = 1.dp.toPx(),
                )
            }
            .padding(horizontal = OtSpace.s8, vertical = OtSpace.s2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .clip(shape)
                .background(
                    color = if (isHovered) {
                        colors.overlay04
                    } else {
                        Color.Transparent
                    },
                    shape = shape,
                )
                .then(
                    if (isMarked) {
                        Modifier.border(width = Hairline, color = colors.border03, shape = shape)
                    } else {
                        Modifier
                    },
                )
                .hoverable(interaction)
                .otMenuGesture(onMenu)
                .combinedClickable(
                    interactionSource = interaction,
                    indication = null,
                    role = Role.Button,
                    onLongClick = onMenu?.let { { it(Offset.Zero) } },
                    onClick = onToggle,
                )
                .height(metrics.row)
                .padding(horizontal = OtSpace.s8),
            horizontalArrangement = Arrangement.spacedBy(OtSpace.s8),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.size(metrics.iconLg), contentAlignment = Alignment.Center) { OtChevron(isOpen) }
            OtText(
                text = title,
                style = OtTheme.type.body.copy(color = colors.content02, fontWeight = OtType.Medium),
                modifier = Modifier.weight(1f),
            )
            AnimatedVisibility(visible = !isOpen && folded != null, enter = fadeIn(), exit = fadeOut()) {
                folded?.invoke()
            }
        }
        if (headEnd != null) {
            headEnd()
        }
    }
}

/** A tab of [OtTabs]: its [key], its words and its state's glyph. */
data class OtTab(
    val key: String,
    val title: String,
    val state: OtStateKind? = null,
)

/**
 * `<ot-tabs>`: a group's terminals; the chosen one lit, a close key on it and under the pointer (not on the phone).
 * [picked] are the tabs chosen together (with Shift or Command), lit as one. [keysOf] a tab's place says its key, shown
 * while the command key is held; the tab [renamed] is a field where its title stands, [rename] hearing what is typed.
 */
@Composable
fun OtTabs(
    tabs: List<OtTab>,
    selected: String?,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    onClose: ((String) -> Unit)? = null,
    onMenu: ((String, Offset) -> Unit)? = null,
    marked: String? = null,
    picked: Set<String> = emptySet(),
    keysOf: (Int) -> String? = { null },
    renamed: String? = null,
    rename: OtRename? = null,
) {
    val isPhone = OtTheme.isPhone
    Row(
        modifier = modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(
            if (isPhone) {
                OtSpace.s4
            } else {
                OtSpace.s2
            },
        ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tabs.forEachIndexed { index, tab ->
            OtTabItem(
                tab = tab,
                modifier = Modifier.otKeyHint(keys = keysOf(index), place = OtKeyHintPlace.End),
                rename = rename?.takeIf { tab.key == renamed },
                isSelected = tab.key == selected,
                isPicked = tab.key in picked,
                isMarked = tab.key == marked,
                onSelect = { onSelect(tab.key) },
                onClose = onClose?.takeIf { !isPhone }?.let { { it(tab.key) } },
                onMenu = onMenu?.let { menu -> { at: Offset -> menu(tab.key, at) } },
            )
        }
    }
}

@Composable
private fun OtTabItem(
    tab: OtTab,
    isSelected: Boolean,
    isPicked: Boolean,
    isMarked: Boolean,
    onSelect: () -> Unit,
    onClose: (() -> Unit)?,
    onMenu: ((Offset) -> Unit)?,
    rename: OtRename?,
    modifier: Modifier = Modifier,
) {
    val colors = OtTheme.colors
    val metrics = OtTheme.metrics
    val isPhone = OtTheme.isPhone
    val interaction = remember { MutableInteractionSource() }
    val isHovered by interaction.collectIsHoveredAsState()
    val shape = RoundedCornerShape(metrics.radiusSm)
    val text = if (isSelected || isPicked) {
        colors.content01
    } else {
        colors.content05
    }
    Row(
        modifier = modifier
            .then(
                if (isPhone) {
                    Modifier
                } else {
                    Modifier.widthIn(min = 84.dp, max = 200.dp)
                },
            )
            .height(metrics.control)
            .clip(shape)
            .background(
                color = when {
                    isSelected -> colors.overlay07
                    isPicked -> colors.tint(color = colors.interactive01, percent = PICKED_PERCENT)
                    isHovered -> colors.overlay04
                    else -> Color.Transparent
                },
                shape = shape,
            )
            .then(
                if (isMarked || isPicked) {
                    Modifier.border(
                        width = Hairline,
                        color = if (isPicked) {
                            colors.interactive01
                        } else {
                            colors.border03
                        },
                        shape = shape,
                    )
                } else {
                    Modifier
                },
            )
            .hoverable(interaction)
            .otMenuGesture(onMenu)
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Tab,
                onLongClick = onMenu?.let { { it(Offset.Zero) } },
                onClick = onSelect,
            )
            .padding(
                start = OtSpace.s8,
                end = if (onClose == null) {
                    OtSpace.s12
                } else {
                    OtSpace.s2
                },
            ),
        horizontalArrangement = Arrangement.spacedBy(OtSpace.s6),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (tab.state != null) {
            OtState(kind = tab.state, quiet = text)
        }
        val titleModifier = if (isPhone) {
            Modifier
        } else {
            Modifier.weight(weight = 1f, fill = false)
        }
        val titleStyle = OtTheme.type.body.copy(color = text)
        if (rename != null) {
            OtTitleEdit(title = tab.title, rename = rename, style = titleStyle, modifier = titleModifier)
        } else {
            OtText(text = tab.title, style = titleStyle, modifier = titleModifier)
        }
        if (onClose != null) {
            Box(modifier = Modifier.size(metrics.controlXs), contentAlignment = Alignment.Center) {
                if (isSelected || isHovered) {
                    OtSmallKey(icon = Lucide.X, label = "Close ${tab.title}", onClick = onClose)
                }
            }
        }
    }
}

/** A small glyph key inside a row or a tab: 22 square, its glyph 12. */
@Composable
fun OtSmallKey(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    val colors = OtTheme.colors
    val metrics = OtTheme.metrics
    val interaction = remember { MutableInteractionSource() }
    val isHovered by interaction.collectIsHoveredAsState()
    val shape = RoundedCornerShape(metrics.radiusXs)
    OtTooltip(label) {
        Box(
            modifier = Modifier
                .size(metrics.controlXs)
                .clip(shape)
                .background(
                    color = if (isHovered) {
                        colors.overlay08
                    } else {
                        Color.Transparent
                    },
                    shape = shape,
                )
                .hoverable(interaction)
                .combinedClickable(
                    interactionSource = interaction,
                    indication = null,
                    role = Role.Button,
                    onClick = onClick,
                ),
            contentAlignment = Alignment.Center,
        ) {
            OtIcon(
                icon = icon,
                tint = if (isHovered) {
                    colors.content01
                } else {
                    colors.content05
                },
                size = metrics.iconSm,
                label = label,
            )
        }
    }
}

/** A row's title longer than this may be cut: the computer shows it whole in a tooltip. */

private val SECTION_MIN = 132.dp

/** How long a fold slides. */
private const val FOLD_MS = 180
private const val TINT_PERCENT = 8
private const val PICKED_PERCENT = 18
