package io.thernal.otto.core.designsystem.components.ot

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.core.designsystem.foundation.ot.OtType
import io.thernal.otto.core.designsystem.overlay.api.domain.placement.OverlayPlacement
import io.thernal.otto.core.designsystem.overlay.api.presentation.dropdown.OverlayDropdown
import io.thernal.otto.core.designsystem.overlay.api.presentation.sheet.OverlayBottomSheet

/**
 * `<ot-menu>`: what floats over the window, at [at] on the computer — the pointer for the right button, a key's bottom
 * left corner for a key's menu, in the window's pixels; on the phone a sheet from the bottom with [whose] named at its
 * top. Both are overlay-kit's, drawn in the window's own tree, so they stay over the desktop's terminals and never
 * open a window of their own. Esc, a press outside or Back closes it ([onDismiss]); the arrows move between its items.
 * On the computer it is called at the window's root, where [at] is measured.
 */
@Composable
fun OtMenu(
    at: IntOffset,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    isWide: Boolean = false,
    whose: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val focus = LocalFocusManager.current
    val keys = Modifier.onPreviewKeyEvent { event ->
        if (event.type != KeyEventType.KeyDown) {
            return@onPreviewKeyEvent false
        }
        when (event.key) {
            Key.DirectionDown -> focus.moveFocus(FocusDirection.Next)

            Key.DirectionUp -> focus.moveFocus(FocusDirection.Previous)

            Key.Escape -> {
                onDismiss()
                true
            }

            else -> false
        }
    }
    if (OtTheme.isPhone) {
        OtMenuSheet(onDismiss = onDismiss, keys = keys, modifier = modifier, whose = whose, content = content)
    } else {
        OtMenuAt(at = at, onDismiss = onDismiss, keys = keys, modifier = modifier, isWide = isWide, content = content)
    }
}

@Composable
private fun OtMenuSheet(
    onDismiss: () -> Unit,
    keys: Modifier,
    modifier: Modifier,
    whose: String?,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = OtTheme.colors
    OverlayBottomSheet(isVisible = true, onDismissRequest = onDismiss, style = otSheetStyle()) {
        Column(
            modifier
                .fillMaxWidth()
                .then(keys)
                // One with a field in it stands on the keyboard.
                .imePadding()
                .padding(start = OtSpace.s8, end = OtSpace.s8, top = OtSpace.s2, bottom = OtSpace.s24),
        ) {
            if (whose != null) {
                OtText(
                    text = whose,
                    style = OtTheme.type.small.copy(color = colors.content05, fontWeight = OtType.Medium),
                    modifier = Modifier.padding(
                        start = OtSpace.s12,
                        end = OtSpace.s12,
                        top = OtSpace.s8,
                        bottom = OtSpace.s6,
                    ),
                )
            }
            content()
        }
    }
}

@Composable
private fun OtMenuAt(
    at: IntOffset,
    onDismiss: () -> Unit,
    keys: Modifier,
    modifier: Modifier,
    isWide: Boolean,
    content: @Composable ColumnScope.() -> Unit,
) {
    val menu = remember { FocusRequester() }
    // The menu's anchor: a point where it opens, so the kit places it — under the point, or above when there is no
    // room, and inside the window.
    Box(Modifier.fillMaxSize()) {
        OverlayDropdown(
            isExpanded = true,
            onExpandedChange = { isOpen ->
                if (!isOpen) {
                    onDismiss()
                }
            },
            menuContent = {
                Column(
                    modifier = modifier
                        .then(
                            if (isWide) {
                                Modifier.width(MENU_WIDE)
                            } else {
                                Modifier.widthIn(min = MENU_LEAST, max = MENU_WIDE)
                            },
                        )
                        .heightIn(max = MENU_TALLEST)
                        .then(keys)
                        .focusRequester(menu)
                        .focusable()
                        .verticalScroll(rememberScrollState())
                        .padding(OtSpace.s4),
                    content = content,
                )
            },
            modifier = Modifier
                .offset { at }
                .size(Hairline),
            placement = OverlayPlacement.BottomEnd,
            isWidthMatchingAnchor = false,
            isToggledByAnchor = false,
            style = otDropdownStyle(),
            content = {},
        )
    }
    LaunchedEffect(menu) { menu.requestFocus() }
}

/**
 * A menu's item: a glyph, its word, quiet words after it ([meta]) and at its end ([end], orange when [isHot]).
 * [isCurrent] is the one Enter takes; [isSeparated] stands apart under a hairline.
 */
@Composable
fun OtMenuItem(
    label: String,
    onClick: () -> Unit,
    icon: ImageVector? = null,
    meta: String? = null,
    end: String? = null,
    isHot: Boolean = false,
    isCurrent: Boolean = false,
    isSeparated: Boolean = false,
    tooltip: String? = null,
) {
    val colors = OtTheme.colors
    val metrics = OtTheme.metrics
    val interaction = remember { MutableInteractionSource() }
    val isHovered by interaction.collectIsHoveredAsState()
    val isFocused by interaction.collectIsFocusedAsState()
    val shape = RoundedCornerShape(metrics.radiusSm)
    if (isSeparated) {
        Spacer(
            Modifier
                .fillMaxWidth()
                .height(OtSpace.s10)
                .drawBehind {
                    val y = size.height - 6.dp.toPx()
                    drawLine(
                        color = colors.border01,
                        start = Offset(x = 4.dp.toPx(), y = y),
                        end = Offset(x = size.width - 4.dp.toPx(), y = y),
                        strokeWidth = 1.dp.toPx(),
                    )
                },
        )
    }
    OtTooltip(tooltip) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(
                    color = when {
                        isHovered || isFocused -> colors.overlay06
                        isCurrent -> colors.overlay08
                        else -> Color.Transparent
                    },
                    shape = shape,
                )
                .hoverable(interaction)
                .focusable(interactionSource = interaction)
                .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
                .onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown &&
                        (event.key == Key.Enter || event.key == Key.NumPadEnter)
                    ) {
                        onClick()
                        true
                    } else {
                        false
                    }
                }
                .defaultMinSize(minHeight = metrics.control)
                .padding(horizontal = OtSpace.s10, vertical = OtSpace.s4),
            horizontalArrangement = Arrangement.spacedBy(OtSpace.s8),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                OtIcon(icon)
            }
            OtText(text = label, style = OtTheme.type.body.copy(color = colors.content01))
            if (meta != null) {
                OtText(
                    text = meta,
                    style = OtTheme.type.small.copy(
                        color = if (isCurrent) {
                            colors.content02
                        } else {
                            colors.content05
                        },
                    ),
                    // It takes the room itself, so that [end] stands at the end.
                    modifier = Modifier.weight(1f),
                )
            } else {
                Spacer(Modifier.weight(1f))
            }
            if (end != null) {
                BasicText(
                    text = end,
                    style = OtTheme.type.small.copy(
                        color = if (isHot) {
                            colors.warning
                        } else if (isCurrent) {
                            colors.content02
                        } else {
                            colors.content05
                        },
                        fontFeatureSettings = OtType.TABULAR,
                    ),
                )
            }
        }
    }
}

/** A menu's line when it has nothing to offer. */
@Composable
fun OtMenuEmpty(text: String) {
    BasicText(
        text = text,
        style = OtTheme.type.body.copy(color = OtTheme.colors.content05),
        modifier = Modifier.padding(OtSpace.s10),
    )
}

/** `<ot-toast>`: what was just done, with Undo; at the bottom's middle. */
@Composable
fun OtToast(
    text: String,
    modifier: Modifier = Modifier,
    onUndo: (() -> Unit)? = null,
) {
    val colors = OtTheme.colors
    val metrics = OtTheme.metrics
    val shape = RoundedCornerShape(metrics.radiusMd)
    Row(
        modifier = modifier
            .shadow(elevation = FLOAT_SHADOW, shape = shape, ambientColor = colors.shadow, spotColor = colors.shadow)
            .clip(shape)
            .background(color = colors.background04, shape = shape)
            .border(width = Hairline, color = colors.border03, shape = shape)
            .defaultMinSize(minHeight = metrics.controlLg)
            .padding(start = OtSpace.s14, end = OtSpace.s6, top = OtSpace.s4, bottom = OtSpace.s4),
        horizontalArrangement = Arrangement.spacedBy(OtSpace.s8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            text = text,
            style = OtTheme.type.body.copy(color = colors.content01),
            modifier = Modifier.padding(end = OtSpace.s8),
        )
        if (onUndo != null) {
            OtButton(label = "Undo", onClick = onUndo, emphasis = OtEmphasis.Secondary)
        }
    }
}

private val FLOAT_SHADOW = 12.dp
private val MENU_LEAST = 176.dp
private val MENU_WIDE = 320.dp
private val MENU_TALLEST = 560.dp
