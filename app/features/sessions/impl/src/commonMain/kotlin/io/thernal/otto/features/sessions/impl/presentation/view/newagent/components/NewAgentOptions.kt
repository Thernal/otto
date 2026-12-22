package io.thernal.otto.features.sessions.impl.presentation.view.newagent.components

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import otto.features.sessions.impl.generated.resources.Res
import otto.features.sessions.impl.generated.resources.new_agent_account
import otto.features.sessions.impl.generated.resources.new_agent_branch
import otto.features.sessions.impl.generated.resources.new_agent_checkout
import otto.features.sessions.impl.generated.resources.new_agent_computer
import otto.features.sessions.impl.generated.resources.new_agent_default_account
import otto.features.sessions.impl.generated.resources.new_agent_default_permission
import otto.features.sessions.impl.generated.resources.new_agent_key
import otto.features.sessions.impl.generated.resources.new_agent_model
import otto.features.sessions.impl.generated.resources.new_agent_options
import otto.features.sessions.impl.generated.resources.new_agent_permission
import otto.features.sessions.impl.generated.resources.new_agent_repo
import otto.features.sessions.impl.generated.resources.new_agent_worktree
import com.composables.icons.lucide.Folder
import com.composables.icons.lucide.GitBranch
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Monitor
import com.composables.icons.lucide.Shield
import com.composables.icons.lucide.Sparkles
import com.composables.icons.lucide.User
import io.thernal.otto.core.designsystem.components.chiprow.DsChipKey
import io.thernal.otto.core.designsystem.components.chiprow.DsChipRow
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.components.slashmenu.DsSlashItem
import io.thernal.otto.core.designsystem.components.slashmenu.DsSlashMenu
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import io.thernal.otto.features.sessions.impl.domain.model.AgentStartPermissionMode
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.mapper.toTitle
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.model.NewAgentOption
import kotlinx.collections.immutable.toImmutableList
import org.jetbrains.compose.resources.stringResource

/** The "/" menu while the draft starts a command, over the row of keys: computer, repo, model, permission mode, branch, account. */
@Composable
internal fun NewAgentOptions(
    state: State<NewAgentOptionsState>,
    onOpen: (NewAgentOption) -> Unit,
    modifier: Modifier = Modifier,
) {
    val options = state.value
    val folder = options.folder ?: stringResource(Res.string.new_agent_repo)
    val model = options.model.name
    val permission = stringResource(
        if (options.permissionMode == AgentStartPermissionMode.Default) {
            Res.string.new_agent_default_permission
        } else {
            options.permissionMode.toTitle()
        },
    )
    val branch = options.branch.ifBlank {
        stringResource(
            if (options.isInWorktree) {
                Res.string.new_agent_worktree
            } else {
                Res.string.new_agent_checkout
            },
        )
    }
    val account = options.account ?: stringResource(Res.string.new_agent_default_account)

    Column(modifier = modifier) {
        if (options.slash.isNotEmpty()) {
            DsSlashMenu(
                items = options.slash
                    .map { option ->
                        DsSlashItem(
                            icon = option.toIcon(),
                            command = option.command,
                            value = when (option) {
                                NewAgentOption.Computer -> options.computer.orEmpty()
                                NewAgentOption.Repo -> folder
                                NewAgentOption.Model -> model
                                NewAgentOption.Permission -> permission
                                NewAgentOption.Branch -> branch
                                NewAgentOption.Account -> account
                            },
                        )
                    }
                    .toImmutableList(),
                selected = 0,
                description = stringResource(Res.string.new_agent_options),
                onSelect = { index -> options.slash.getOrNull(index)?.let(onOpen) },
            )
        }
        DsChipRow {
            if (options.computer != null) {
                NewAgentKey(
                    option = NewAgentOption.Computer,
                    label = options.computer,
                    description = stringResource(Res.string.new_agent_computer),
                    onOpen = onOpen,
                )
            }
            NewAgentKey(
                option = NewAgentOption.Repo,
                label = folder,
                description = stringResource(Res.string.new_agent_repo),
                onOpen = onOpen,
            )
            NewAgentKey(
                option = NewAgentOption.Model,
                label = model,
                description = stringResource(Res.string.new_agent_model),
                onOpen = onOpen,
            )
            NewAgentKey(
                option = NewAgentOption.Permission,
                label = permission,
                description = stringResource(Res.string.new_agent_permission),
                onOpen = onOpen,
            )
            NewAgentKey(
                option = NewAgentOption.Branch,
                label = branch,
                description = stringResource(Res.string.new_agent_branch),
                onOpen = onOpen,
            )
            NewAgentKey(
                option = NewAgentOption.Account,
                label = account,
                description = stringResource(Res.string.new_agent_account),
                onOpen = onOpen,
            )
        }
    }
}

@Composable
private fun NewAgentKey(
    option: NewAgentOption,
    label: String,
    description: String,
    onOpen: (NewAgentOption) -> Unit,
) {
    DsChipKey(
        label = label,
        description = stringResource(Res.string.new_agent_key, description, label),
        onClick = { onOpen(option) },
        lead = {
            DsIcon(icon = option.toIcon(), contentDescription = null, size = DsTheme.size.iconSm)
        },
    )
}

private fun NewAgentOption.toIcon(): ImageVector {
    return when (this) {
        NewAgentOption.Computer -> Lucide.Monitor
        NewAgentOption.Repo -> Lucide.Folder
        NewAgentOption.Model -> Lucide.Sparkles
        NewAgentOption.Permission -> Lucide.Shield
        NewAgentOption.Branch -> Lucide.GitBranch
        NewAgentOption.Account -> Lucide.User
    }
}
