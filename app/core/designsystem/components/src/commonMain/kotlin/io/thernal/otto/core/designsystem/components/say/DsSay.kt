package io.thernal.otto.core.designsystem.components.say

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Sparkles
import io.thernal.otto.core.designsystem.components.button.DsButton
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis
import io.thernal.otto.core.designsystem.components.button.DsButtonSize
import io.thernal.otto.core.designsystem.components.button.emphasis.primary
import io.thernal.otto.core.designsystem.components.button.emphasis.quiet
import io.thernal.otto.core.designsystem.components.button.emphasis.secondary
import io.thernal.otto.core.designsystem.components.button.size.small
import io.thernal.otto.core.designsystem.components.density.DsDensity
import io.thernal.otto.core.designsystem.components.say.preview.DsSayPreview
import io.thernal.otto.core.designsystem.components.say.preview.DsSayPreviewProvider
import io.thernal.otto.core.designsystem.components.state.DsState
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.components.text.LocalContentColor
import io.thernal.otto.core.designsystem.components.text.LocalTextStyle
import io.thernal.otto.core.designsystem.foundation.theme.DsAccentsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * Otto's word, with no card: a [title] with its [description] folded under it ([isOpen] shows it), led by [icon] or by
 * a [state]'s glyph. [linkLabel] adds a link at the title's end, [keys] a few plain keys under it. [landed] rules its
 * side where you landed on it.
 */
@Composable
fun DsSay(
    title: String,
    isOpen: Boolean,
    callbacks: DsSayCallbacks,
    modifier: Modifier = Modifier,
    icon: ImageVector = Lucide.Sparkles,
    state: DsState? = null,
    stateDescription: String? = null,
    linkLabel: String? = null,
    landed: DsSayLanded? = null,
    density: DsDensity = DsDensity.Touch,
    keys: (@Composable () -> Unit)? = null,
    description: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val colors = DsTheme.colors
    val space = DsTheme.space
    val rule = DsTheme.borderWidth.edge
    val ruleColor = when (landed) {
        DsSayLanded.Attention -> colors.attention
        DsSayLanded.Failed -> colors.danger
        null -> Color.Transparent
    }
    val ruleRoom = if (landed != null) {
        space.space10
    } else {
        0.dp
    }
    // What is under the title lines up with the title, past the glyph.
    val indent = DsTheme.frame.glyphSmall + space.space10

    Column(
        modifier = modifier
            .drawBehind {
                val x = if (layoutDirection == LayoutDirection.Rtl) {
                    size.width - rule.toPx()
                } else {
                    0f
                }
                drawRect(
                    color = ruleColor,
                    topLeft = Offset(x = x, y = 0f),
                    size = Size(width = rule.toPx(), height = size.height),
                )
            }
            .padding(start = ruleRoom),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(space.space8),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SayHead(
                title = title,
                isOpen = isOpen,
                isFoldable = description != null,
                onToggle = callbacks.onToggle,
                icon = icon,
                state = state,
                stateDescription = stateDescription,
                density = density,
                modifier = Modifier.weight(weight = 1f, fill = density == DsDensity.Touch),
            )
            if (linkLabel != null) {
                DsButton(
                    onClick = callbacks.onLink,
                    emphasis = DsButtonEmphasis.quiet,
                    size = DsButtonSize.small,
                ) {
                    DsText(text = linkLabel)
                }
            }
        }
        if (description != null) {
            AnimatedVisibility(
                visible = isOpen,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                CompositionLocalProvider(
                    LocalTextStyle provides DsTheme.typography.label,
                    LocalContentColor provides colors.content02,
                ) {
                    Column(
                        modifier = Modifier.padding(start = indent, bottom = space.space4),
                        verticalArrangement = Arrangement.spacedBy(space.space8),
                        content = description,
                    )
                }
            }
        }
        if (keys != null) {
            if (density == DsDensity.Touch) {
                DsSayKeys(gap = space.space8, modifier = Modifier.padding(start = indent, top = space.space4)) {
                    keys()
                }
            } else {
                FlowRow(
                    modifier = Modifier.padding(start = indent, top = space.space4),
                    horizontalArrangement = Arrangement.spacedBy(space.space8),
                    verticalArrangement = Arrangement.spacedBy(space.space8),
                ) {
                    keys()
                }
            }
        }
    }
}

@DsAccentsPreview
@Composable
private fun Preview(@PreviewParameter(DsSayPreviewProvider::class) preview: DsSayPreview) {
    DsSay(
        title = preview.title,
        isOpen = preview.isOpen,
        callbacks = DsSayCallbacks(onToggle = {}),
        modifier = Modifier.padding(horizontal = DsTheme.space.gutter),
        state = preview.state,
        linkLabel = preview.linkLabel,
        landed = preview.landed,
        density = preview.density,
        keys = if (preview.keys.isEmpty()) {
            null
        } else {
            {
                preview.keys.forEachIndexed { index, key ->
                    DsButton(
                        onClick = {},
                        emphasis = if (index == 0) {
                            DsButtonEmphasis.primary
                        } else {
                            DsButtonEmphasis.secondary
                        },
                        size = DsButtonSize.small,
                    ) {
                        DsText(text = key)
                    }
                }
            }
        },
        description = { DsText(text = preview.description) },
    )
}
