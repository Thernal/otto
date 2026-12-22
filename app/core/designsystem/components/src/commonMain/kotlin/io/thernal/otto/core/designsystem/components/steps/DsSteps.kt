package io.thernal.otto.core.designsystem.components.steps

import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/**
 * Where a short flow is: the steps before [current] (1-based) filled as done, [current] in the primary
 * container, the rest outlined. [description] names the flow for a screen reader.
 */
@Composable
fun DsSteps(
    steps: ImmutableList<String>,
    current: Int,
    description: String,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        modifier = modifier.semantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space8),
        verticalArrangement = Arrangement.spacedBy(DsTheme.space.space8),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        steps.forEachIndexed { index, label ->
            val number = index + 1
            Step(
                number = number,
                label = label,
                stage = when {
                    number < current -> Stage.Done
                    number == current -> Stage.Current
                    else -> Stage.Ahead
                },
                hasRuleBefore = index > 0,
            )
        }
    }
}

private enum class Stage { Done, Current, Ahead }

@Composable
private fun Step(
    number: Int,
    label: String,
    stage: Stage,
    hasRuleBefore: Boolean,
) {
    val colors = DsTheme.colors
    val typography = DsTheme.typography
    val shape = CircleShape
    val scheme = MaterialTheme.colorScheme
    val textColor = if (stage == Stage.Ahead) {
        colors.content03
    } else {
        colors.content01
    }
    val (fill, ink, outline) = when (stage) {
        Stage.Done -> Triple(first = scheme.primary, second = scheme.onPrimary, third = Color.Transparent)

        Stage.Current -> Triple(
            first = scheme.primaryContainer,
            second = scheme.onPrimaryContainer,
            third = Color.Transparent,
        )

        Stage.Ahead -> Triple(first = Color.Transparent, second = textColor, third = scheme.outlineVariant)
    }
    val style = typography.caption.copy(fontWeight = typography.weights.medium)

    Row(
        modifier = Modifier.semantics { selected = stage == Stage.Current },
        horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space6),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (hasRuleBefore) {
            Box(
                modifier = Modifier
                    .padding(end = DsTheme.space.space2)
                    .width(DsTheme.space.space16)
                    .height(DsTheme.borderWidth.hairline)
                    .background(colors.border01),
            )
        }
        Box(
            modifier = Modifier
                .background(color = fill, shape = shape)
                .border(width = DsTheme.borderWidth.hairline, color = outline, shape = shape)
                .defaultMinSize(minWidth = DsTheme.space.space24, minHeight = DsTheme.space.space24)
                .padding(horizontal = DsTheme.space.space4),
            contentAlignment = Alignment.Center,
        ) {
            DsText(
                text = number.toString(),
                style = style,
                color = ink,
            )
        }
        DsText(text = label, style = style, color = textColor, maxLines = 1)
    }
}

@DsPreview
@Composable
private fun Preview() {
    DsSteps(steps = persistentListOf("Sign in", "Pair", "Notify"), current = 2, description = "Getting started")
}
