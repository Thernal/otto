package io.thernal.otto.core.designsystem.components.ot

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.core.designsystem.foundation.ot.OtType

/** How loud a button is: the one action of a place, an outlined one, a word alone, or plain. */
enum class OtEmphasis {
    Primary,
    Secondary,
    Ghost,
    Plain,
}

/** `<ot-button>`: 28 high (44 on the phone), the word small and medium; [isDanger] is what is not taken back. */
@Composable
fun OtButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    emphasis: OtEmphasis = OtEmphasis.Secondary,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    isDanger: Boolean = false,
    tooltip: String? = null,
) {
    val colors = OtTheme.colors
    val metrics = OtTheme.metrics
    val interaction = remember { MutableInteractionSource() }
    val isHovered by interaction.collectIsHoveredAsState()
    val shape = RoundedCornerShape(metrics.radiusSm)
    val fill = when (emphasis) {
        OtEmphasis.Primary -> if (isHovered) {
            Color.White.copy(
                alpha = 0.08f,
            ).compositeOver(colors.interactive01)
        } else {
            colors.interactive01
        }

        OtEmphasis.Secondary -> if (isHovered) {
            colors.overlay07
        } else {
            colors.overlay03
        }

        OtEmphasis.Ghost, OtEmphasis.Plain -> if (isHovered) {
            colors.overlay07
        } else {
            Color.Transparent
        }
    }
    val text = when {
        emphasis == OtEmphasis.Primary -> colors.contentOnAccent
        isDanger -> colors.dangerText
        emphasis == OtEmphasis.Ghost -> colors.content02
        else -> colors.content01
    }
    val style = if (OtTheme.isPhone) {
        OtTheme.type.body
    } else {
        OtTheme.type.small
    }
    OtTooltip(tooltip) {
        Row(
            modifier = modifier
                .alpha(
                    if (enabled) {
                        1f
                    } else {
                        DISABLED_ALPHA
                    },
                )
                .height(metrics.control)
                .clip(shape)
                .background(color = fill, shape = shape)
                .then(
                    if (emphasis == OtEmphasis.Secondary) {
                        Modifier.border(
                            width = Hairline,
                            color = colors.border02,
                            shape = shape,
                        )
                    } else {
                        Modifier
                    },
                )
                .hoverable(interaction)
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    enabled = enabled,
                    role = Role.Button,
                    onClick = onClick,
                )
                .padding(horizontal = OtSpace.s12),
            horizontalArrangement = Arrangement.spacedBy(space = OtSpace.s6, alignment = Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                OtIcon(icon = icon, tint = text, size = metrics.iconSm)
            }
            BasicText(
                text = label,
                style = style.copy(color = text, fontWeight = OtType.Medium),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** `<ot-icon-button>`: a glyph in a 28 square (44 on the phone); [isOn] for a pressed or open one. */
@Composable
fun OtIconButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isOn: Boolean = false,
    tooltip: String? = label,
    enabled: Boolean = true,
) {
    val colors = OtTheme.colors
    val metrics = OtTheme.metrics
    val interaction = remember { MutableInteractionSource() }
    val isHovered by interaction.collectIsHoveredAsState()
    val shape = RoundedCornerShape(metrics.radiusSm)
    OtTooltip(tooltip) {
        Box(
            modifier = modifier
                .size(metrics.control)
                .clip(shape)
                .background(
                    color = when {
                        isOn -> colors.overlay07
                        isHovered -> colors.overlay06
                        else -> Color.Transparent
                    },
                    shape = shape,
                )
                .hoverable(interaction)
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    enabled = enabled,
                    role = Role.Button,
                    onClick = onClick,
                )
                .semantics { contentDescription = label },
            contentAlignment = Alignment.Center,
        ) {
            OtIcon(
                icon = icon,
                tint = if (isOn || isHovered) {
                    colors.content01
                } else {
                    colors.content05
                },
            )
        }
    }
}

/** A field's shape: a form's (32), [Slim] in a section (28), [Round] for the phone's message. */
enum class OtFieldSize {
    Md,
    Slim,
    Round,
}

/** `<ot-field>`: a text field with a glyph before it and keys after it; the whole field is the target. */
@Composable
fun OtField(
    value: String,
    onValue: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    size: OtFieldSize = OtFieldSize.Md,
    icon: ImageVector? = null,
    focusRequester: FocusRequester? = null,
    singleLine: Boolean = true,
    onEnter: (() -> Unit)? = null,
    onKey: ((KeyEvent) -> Boolean)? = null,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    // As the field keeps it itself, but for where the cursor starts: after what is there already, not before it.
    var held by remember { mutableStateOf(TextFieldValue(text = value, selection = TextRange(value.length))) }
    var last by remember(value) { mutableStateOf(value) }
    val colors = OtTheme.colors
    val metrics = OtTheme.metrics
    val interaction = remember { MutableInteractionSource() }
    val isFocused by interaction.collectIsFocusedAsState()
    val shape = when (size) {
        OtFieldSize.Md -> RoundedCornerShape(metrics.radiusMd)
        OtFieldSize.Slim -> RoundedCornerShape(metrics.radiusSm)
        OtFieldSize.Round -> CircleShape
    }
    val height = when (size) {
        OtFieldSize.Md -> if (OtTheme.isPhone) {
            metrics.control + OtSpace.s4
        } else {
            metrics.controlLg
        }

        OtFieldSize.Slim -> metrics.control

        OtFieldSize.Round -> metrics.control + OtSpace.s4
    }
    val style = (
        if (OtTheme.isPhone) {
            OtTheme.type.read
        } else {
            OtTheme.type.body
        }
        ).copy(color = colors.content01)
    Row(
        modifier = modifier
            .defaultMinSize(minHeight = height)
            .clip(shape)
            .background(
                color = if (size == OtFieldSize.Slim) {
                    colors.overlay03
                } else {
                    colors.background03
                },
                shape = shape,
            )
            .border(
                width = Hairline,
                color = if (isFocused) {
                    colors.overlay25
                } else {
                    colors.border02
                },
                shape = shape,
            )
            .padding(
                start = when (size) {
                    OtFieldSize.Md -> OtSpace.s12
                    OtFieldSize.Slim -> OtSpace.s8
                    OtFieldSize.Round -> OtSpace.s16
                },
                end = if (size == OtFieldSize.Round) {
                    OtSpace.s2
                } else {
                    OtSpace.s6
                },
            ),
        horizontalArrangement = Arrangement.spacedBy(OtSpace.s8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            OtIcon(icon)
        }
        Box(modifier = Modifier.weight(1f).padding(vertical = OtSpace.s4), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) {
                BasicText(text = placeholder, style = style.copy(color = colors.content05), maxLines = 1)
            }
            BasicTextField(
                value = held.copy(text = value),
                onValueChange = { next ->
                    val isTyped = next.text != last
                    held = next
                    last = next.text
                    if (isTyped) {
                        onValue(next.text)
                    }
                },
                singleLine = singleLine,
                maxLines = if (singleLine) {
                    1
                } else {
                    6
                },
                textStyle = style,
                cursorBrush = SolidColor(colors.content01),
                interactionSource = interaction,
                keyboardOptions = KeyboardOptions(
                    imeAction = if (onEnter != null) {
                        ImeAction.Send
                    } else {
                        ImeAction.Default
                    },
                ),
                keyboardActions = KeyboardActions(onSend = { onEnter?.invoke() }, onDone = { onEnter?.invoke() }),
                modifier = Modifier
                    .then(
                        if (focusRequester != null) {
                            Modifier.focusRequester(focusRequester)
                        } else {
                            Modifier
                        },
                    )
                    .onPreviewKeyEvent { event -> onKey?.invoke(event) ?: false }
                    .fillMaxWidth(),
            )
        }
        trailing()
    }
}

/** `<ot-checkbox>`: ticked in the accent; [checked] `null` keeps the slot for a row that cannot be ticked. */
@Composable
fun OtCheckbox(
    checked: Boolean?,
    modifier: Modifier = Modifier,
    isCircle: Boolean = false,
) {
    val colors = OtTheme.colors
    val metrics = OtTheme.metrics
    if (checked == null) {
        Box(modifier.size(metrics.iconLg))
        return
    }
    val size = if (isCircle) {
        metrics.icon - OtSpace.s2
    } else {
        metrics.iconLg
    }
    val shape = if (isCircle) {
        CircleShape
    } else {
        RoundedCornerShape(metrics.radiusXs)
    }
    val fill = when {
        !checked -> Color.Transparent
        isCircle -> colors.content05
        else -> colors.interactive01
    }
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(color = fill, shape = shape)
            .then(
                if (checked) {
                    Modifier
                } else {
                    Modifier.border(
                        width = if (isCircle) {
                            1.5.dp
                        } else {
                            Hairline
                        },
                        color = colors.content05,
                        shape = shape,
                    )
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) {
            OtIcon(
                icon = Lucide.Check,
                tint = if (isCircle) {
                    colors.background01
                } else {
                    colors.contentOnAccent
                },
                size = if (isCircle) {
                    size - OtSpace.s6
                } else {
                    metrics.iconSm
                },
            )
        }
    }
}

private const val DISABLED_ALPHA = 0.5f
