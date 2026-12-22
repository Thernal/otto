package io.thernal.otto.desktop.desk

import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
import com.composables.icons.lucide.Folder
import com.composables.icons.lucide.GitBranch
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Sparkles
import com.composables.icons.lucide.User
import com.composables.icons.lucide.Users
import io.thernal.otto.core.designsystem.components.button.DsButton
import io.thernal.otto.core.designsystem.components.button.DsButtonSize
import io.thernal.otto.core.designsystem.components.button.size.small
import io.thernal.otto.core.designsystem.components.infosheet.DsInfoList
import io.thernal.otto.core.designsystem.components.infosheet.DsInfoRow
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import kotlinx.collections.immutable.toImmutableList

/** An agent's facts: where it works, its branch, model, account, who started it and its context. */
@Composable
internal fun DeskAgentInfoDialog(
    agent: DeskAgentItem,
    onDismiss: () -> Unit,
) {
    val rows = listOfNotNull(
        DsInfoRow(Lucide.Folder, "Where", agent.repo, detail = agent.path, isDetailCode = true),
        agent.branch.takeIf { it.isNotEmpty() }?.let {
            DsInfoRow(Lucide.GitBranch, "Branch", it, detail = "Own worktree".takeIf { agent.isWorktree })
        },
        agent.model?.let { DsInfoRow(Lucide.Sparkles, "Model", it) },
        agent.account?.let { DsInfoRow(Lucide.User, "Account", it, detail = agent.context?.let { used -> "Context $used%" }) },
        agent.parentName?.let { DsInfoRow(Lucide.Users, "Started by", it) },
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { DsText(text = agent.name, style = DsTheme.typography.heading) },
        text = { DsInfoList(rows = rows.toImmutableList()) },
        confirmButton = { DsButton(onClick = onDismiss, size = DsButtonSize.small) { DsText(text = "Done") } },
        containerColor = DsTheme.colors.background02,
    )
}
