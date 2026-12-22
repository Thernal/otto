package io.thernal.otto.desktop.desk

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import com.composables.icons.lucide.ChevronsDownUp
import com.composables.icons.lucide.ChevronsUpDown
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis
import io.thernal.otto.core.designsystem.components.button.DsButtonSize
import io.thernal.otto.core.designsystem.components.button.DsIconButton
import io.thernal.otto.core.designsystem.components.button.emphasis.quiet
import io.thernal.otto.core.designsystem.components.button.size.small
import io.thernal.otto.core.designsystem.components.density.DsDensity
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * "Agents" and, beside it, the New agent key; at the row's end the key that folds every folder ([isAnyOpen]) or opens
 * them all — none while there is no folder ([hasFolders] false).
 */
@Composable
internal fun DeskAgentsHead(
    onNew: () -> Unit,
    modifier: Modifier = Modifier,
    hasFolders: Boolean = false,
    isAnyOpen: Boolean = false,
    onToggleAll: () -> Unit = {},
) {
    val colors = DsTheme.colors
    val typography = DsTheme.typography
    val space = DsTheme.space
    val rule = DsTheme.borderWidth.hairline
    Row(
        modifier = modifier
            .fillMaxWidth()
            .drawBehind { drawLine(colors.border01, Offset.Zero, Offset(size.width, 0f), rule.toPx()) }
            .padding(start = space.space16, top = space.space4, end = space.space8, bottom = space.space2),
        horizontalArrangement = Arrangement.spacedBy(space.space8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DsText(text = "Agents", style = typography.label.copy(fontWeight = typography.weights.medium), maxLines = 1)
        DsIconButton(
            icon = Lucide.Plus,
            contentDescription = "New agent",
            onClick = onNew,
            emphasis = DsButtonEmphasis.quiet,
            size = DsButtonSize.small,
            density = DsDensity.Desk,
            tooltip = "New agent  ${DeskChords.NewAgent.label()}",
        )
        Spacer(modifier = Modifier.weight(1f))
        if (hasFolders) {
            val label = if (isAnyOpen) "Collapse all folders" else "Expand all folders"
            DsIconButton(
                icon = if (isAnyOpen) Lucide.ChevronsDownUp else Lucide.ChevronsUpDown,
                contentDescription = label,
                onClick = onToggleAll,
                emphasis = DsButtonEmphasis.quiet,
                size = DsButtonSize.small,
                density = DsDensity.Desk,
                tooltip = label,
            )
        }
    }
}
