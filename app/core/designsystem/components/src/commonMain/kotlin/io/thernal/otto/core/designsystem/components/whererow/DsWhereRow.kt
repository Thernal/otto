package io.thernal.otto.core.designsystem.components.whererow

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.contentDescription
import com.composables.icons.lucide.Copy
import com.composables.icons.lucide.Folder
import com.composables.icons.lucide.Info
import com.composables.icons.lucide.Lucide
import io.thernal.otto.core.designsystem.components.density.DsDensity
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.components.modifier.pressable
import io.thernal.otto.core.designsystem.components.path.RepoPath
import io.thernal.otto.core.designsystem.foundation.theme.DsAccentsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * The row under an agent's chat head: the project's [path], a mark when it works in its own worktree
 * ([worktreeDescription]), after the path the [host] it runs on ("· Quiet Heron"), and an info mark. The whole row opens the agent's info; [label] names that.
 */
@Composable
fun DsWhereRow(
    path: String,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    density: DsDensity = DsDensity.Touch,
    worktreeDescription: String? = null,
    host: String? = null,
) {
    val colors = DsTheme.colors
    val space = DsTheme.space
    val interactionSource = remember { MutableInteractionSource() }
    val rule = DsTheme.borderWidth.hairline
    val ruleColor = colors.border01
    val isDesk = density == DsDensity.Desk

    Row(
        modifier = modifier
            .fillMaxWidth()
            .pressable(onPress = onClick, interactionSource = interactionSource, label = label)
            .drawBehind {
                val y = size.height - rule.toPx() / 2
                drawLine(
                    color = ruleColor,
                    start = Offset(x = 0f, y = y),
                    end = Offset(x = size.width, y = y),
                    strokeWidth = rule.toPx(),
                )
            }
            .defaultMinSize(
                minHeight = if (isDesk) {
                    DsTheme.frame.keyDesk
                } else {
                    DsTheme.size.targetMin
                },
            )
            .padding(
                horizontal = if (isDesk) {
                    space.space24
                } else {
                    space.gutter
                },
            ),
        horizontalArrangement = Arrangement.spacedBy(space.space12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DsIcon(icon = Lucide.Folder, contentDescription = null, size = DsTheme.size.iconXs, tint = colors.content02)
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(space.space6),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RepoPath(
                path = path,
                style = DsTheme.typography.caption,
                color = colors.content01,
                modifier = Modifier.weight(weight = 1f, fill = false),
            )
            if (host != null) {
                DsText(text = "· $host", style = DsTheme.typography.caption, color = colors.content02, maxLines = 1)
            }
        }
        if (worktreeDescription != null) {
            DsIcon(
                icon = Lucide.Copy,
                contentDescription = worktreeDescription,
                size = DsTheme.size.iconXs,
                tint = colors.content02,
            )
        }
        DsIcon(icon = Lucide.Info, contentDescription = null, size = DsTheme.size.iconSm, tint = colors.content02)
    }
}

@DsAccentsPreview
@Composable
private fun Preview() {
    Column {
        DsWhereRow(
            path = "~/Desktop/Projects/Otto/app/ComposeMultiplatform",
            label = "Info",
            onClick = {},
            worktreeDescription = "Own worktree",
        )
        DsWhereRow(path = "~/Desktop/Projects/Atlas", label = "Info", onClick = {}, density = DsDensity.Desk)
    }
}
