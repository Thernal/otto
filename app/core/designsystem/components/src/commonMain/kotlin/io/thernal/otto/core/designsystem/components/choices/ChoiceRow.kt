package io.thernal.otto.core.designsystem.components.choices

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Sparkles
import io.thernal.otto.core.designsystem.components.density.DsDensity
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

@Composable
internal fun ChoiceRow(
    choice: DsChoice,
    isSelected: Boolean,
    pickLabel: String,
    onClick: () -> Unit,
    density: DsDensity,
    modifier: Modifier = Modifier,
) {
    val colors = DsTheme.colors
    val typography = DsTheme.typography
    val space = DsTheme.space
    val scheme = MaterialTheme.colorScheme
    val isDesk = density == DsDensity.Desk
    val ink = if (isSelected) {
        scheme.onSecondaryContainer
    } else {
        colors.content01
    }
    val quietInk = if (isSelected) {
        scheme.onSecondaryContainer
    } else {
        colors.content02
    }
    val fill by animateColorAsState(
        targetValue = if (isSelected) {
            scheme.secondaryContainer
        } else {
            scheme.secondaryContainer.copy(alpha = 0f)
        },
        label = "choiceFill",
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(DsTheme.rounding.radiusSm)
            .background(fill)
            .pointerHoverIcon(PointerIcon.Hand)
            .selectable(selected = isSelected, role = Role.RadioButton, onClick = onClick)
            .defaultMinSize(
                minHeight = if (isDesk) {
                    DsTheme.frame.keyDesk
                } else {
                    DsTheme.size.targetMin
                },
            )
            .padding(
                horizontal = space.space12,
                vertical = if (isDesk) {
                    space.space4
                } else {
                    space.space6
                },
            ),
        horizontalArrangement = Arrangement.spacedBy(space.space12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioMark(isSelected = isSelected, color = quietInk)
        Column(modifier = Modifier.weight(1f)) {
            DsText(text = choice.text, style = typography.label, color = ink)
            if (choice.detail != null) {
                DsText(text = choice.detail, style = typography.caption, color = quietInk)
            }
        }
        if (choice.isPick) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(space.space4),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DsIcon(icon = Lucide.Sparkles, contentDescription = null, size = DsTheme.size.iconSm, tint = ink)
                DsText(
                    text = pickLabel,
                    style = typography.caption.copy(fontWeight = typography.weights.medium),
                    color = ink,
                    maxLines = 1,
                )
            }
        }
    }
}
