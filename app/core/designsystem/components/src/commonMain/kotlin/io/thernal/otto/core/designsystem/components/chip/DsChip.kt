package io.thernal.otto.core.designsystem.components.chip

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.components.text.LocalContentColor
import io.thernal.otto.core.designsystem.components.text.LocalTextStyle
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * Material's filter chip: one of a few peers, the chosen one filled with the secondary container, the others
 * outlined. [content] is its label (a text, an account); [count] follows it. Pressed over the whole touch floor.
 * [role] is how a screen reader announces it: a tab of a filter, or a button where a press opens or does something.
 */
@Composable
fun DsChip(
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    count: String? = null,
    role: Role = Role.Tab,
    content: @Composable RowScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val typography = DsTheme.typography
    val contentColor = if (isSelected) {
        scheme.onSecondaryContainer
    } else {
        scheme.onSurfaceVariant
    }
    Box(
        modifier = modifier.defaultMinSize(minHeight = DsTheme.size.targetMin),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            selected = isSelected,
            onClick = onClick,
            modifier = Modifier.pointerHoverIcon(PointerIcon.Hand).semantics {
                if (role == Role.Tab) {
                    selected = isSelected
                }
                this.role = role
            },
            shape = DsTheme.rounding.radiusXs,
            color = if (isSelected) {
                scheme.secondaryContainer
            } else {
                scheme.surface
            },
            contentColor = contentColor,
            border = if (isSelected) {
                null
            } else {
                BorderStroke(width = DsTheme.borderWidth.hairline, color = scheme.outlineVariant)
            },
        ) {
            Row(
                modifier = Modifier
                    .height(ChipHeight)
                    .padding(horizontal = DsTheme.space.space12),
                horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space6),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CompositionLocalProvider(
                    LocalTextStyle provides typography.label.copy(fontWeight = typography.weights.medium),
                    LocalContentColor provides contentColor,
                ) {
                    content()
                    if (count != null) {
                        DsText(text = count, color = contentColor.copy(alpha = COUNT_ALPHA))
                    }
                }
            }
        }
    }
}

private val ChipHeight = 32.dp
private const val COUNT_ALPHA = 0.7f

@DsPreview
@Composable
private fun Preview() {
    Row(horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space6)) {
        DsChip(isSelected = true, onClick = {}, count = "8") {
            DsText(text = "All")
        }
        DsChip(isSelected = false, onClick = {}, count = "3") {
            DsText(text = "personal")
        }
    }
}
