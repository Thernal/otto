package io.thernal.otto.core.designsystem.components.chiprow

import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.Folder
import com.composables.icons.lucide.Lucide
import io.thernal.otto.core.designsystem.components.density.DsDensity
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsAccentsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * One option of a [DsChipRow], as Material's assist chip: its [lead] (an icon, a model's letter), its [label] and a
 * chevron, since a press opens its list. [description] names the option aloud.
 */
@Composable
fun DsChipKey(
    label: String,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    density: DsDensity = DsDensity.Touch,
    lead: (@Composable () -> Unit)? = null,
) {
    val colors = DsTheme.colors
    val typography = DsTheme.typography
    val isDesk = density == DsDensity.Desk

    AssistChip(
        onClick = onClick,
        label = {
            DsText(
                text = label,
                style = if (isDesk) {
                    typography.caption
                } else {
                    typography.label
                },
                color = colors.content01,
                maxLines = 1,
            )
        },
        modifier = modifier
            .defaultMinSize(
                minHeight = if (isDesk) {
                    DsTheme.frame.keyDesk
                } else {
                    DsTheme.size.targetMin
                },
            )
            .semantics { contentDescription = description },
        leadingIcon = lead,
        trailingIcon = {
            DsIcon(
                icon = Lucide.ChevronDown,
                contentDescription = null,
                size = DsTheme.size.iconSm,
                tint = colors.content02,
            )
        },
        shape = DsTheme.rounding.radiusPill,
        colors = AssistChipDefaults.assistChipColors(containerColor = colors.background01),
    )
}

@DsAccentsPreview
@Composable
private fun Preview() {
    DsChipKey(label = "Otto · app", description = "Repo", onClick = {}) {
        DsIcon(icon = Lucide.Folder, contentDescription = null, size = DsTheme.size.iconSm)
    }
}
