package io.thernal.otto.core.designsystem.components.infosheet

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import com.composables.icons.lucide.Cpu
import com.composables.icons.lucide.Folder
import com.composables.icons.lucide.GitBranch
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Sparkles
import com.composables.icons.lucide.Users
import io.thernal.otto.core.designsystem.foundation.theme.DsAccentsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/** An agent's facts, one under another, divided by hairlines: what a [DsInfoSheet] holds. */
@Composable
fun DsInfoList(
    rows: ImmutableList<DsInfoRow>,
    modifier: Modifier = Modifier,
) {
    val rule = DsTheme.borderWidth.hairline
    val ruleColor = DsTheme.colors.border01

    Column(modifier = modifier) {
        rows.forEachIndexed { index, row ->
            InfoListItem(
                row = row,
                modifier = Modifier.drawBehind {
                    if (index > 0) {
                        val y = rule.toPx() / 2
                        drawLine(
                            color = ruleColor,
                            start = Offset(x = 0f, y = y),
                            end = Offset(x = size.width, y = y),
                            strokeWidth = rule.toPx(),
                        )
                    }
                },
            )
        }
    }
}

@DsAccentsPreview
@Composable
private fun Preview() {
    DsInfoList(
        rows = persistentListOf(
            DsInfoRow(
                icon = Lucide.Folder,
                label = "Repo",
                value = "Otto · app",
                detail = "~/Desktop/Projects/Otto/app/ComposeMultiplatform",
                isDetailCode = true,
            ),
            DsInfoRow(icon = Lucide.GitBranch, label = "Branch", value = "agent/1", detail = "Own worktree"),
            DsInfoRow(icon = Lucide.Sparkles, label = "Model", value = "Opus"),
            DsInfoRow(icon = Lucide.Users, label = "Started by", value = "Notification taps", onClick = {}),
            DsInfoRow(icon = Lucide.Cpu, label = "Context", value = "42%"),
        ),
        modifier = Modifier.padding(horizontal = DsTheme.space.gutter),
    )
}
