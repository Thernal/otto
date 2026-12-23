package io.thernal.otto.features.sessions.impl.presentation.view.newagent.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.composables.icons.lucide.Folder
import com.composables.icons.lucide.GitBranch
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Monitor
import com.composables.icons.lucide.Shield
import com.composables.icons.lucide.Sparkles
import com.composables.icons.lucide.User
import io.thernal.otto.core.designsystem.components.ot.OtGroup
import io.thernal.otto.core.designsystem.components.ot.OtGroupRow
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.mapper.toTitle
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.model.NewAgentOption
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import otto.features.sessions.impl.generated.resources.Res
import otto.features.sessions.impl.generated.resources.new_agent_account
import otto.features.sessions.impl.generated.resources.new_agent_branch
import otto.features.sessions.impl.generated.resources.new_agent_checkout
import otto.features.sessions.impl.generated.resources.new_agent_choose
import otto.features.sessions.impl.generated.resources.new_agent_computer
import otto.features.sessions.impl.generated.resources.new_agent_default_account
import otto.features.sessions.impl.generated.resources.new_agent_how
import otto.features.sessions.impl.generated.resources.new_agent_model
import otto.features.sessions.impl.generated.resources.new_agent_permission
import otto.features.sessions.impl.generated.resources.new_agent_repo
import otto.features.sessions.impl.generated.resources.new_agent_where
import otto.features.sessions.impl.generated.resources.new_agent_worktree

/** Where the agent works and how, a row each with what is chosen; a tap opens the row's choices. */
@Composable
internal fun NewAgentOptions(
    state: State<NewAgentOptionsState>,
    onOpen: (NewAgentOption) -> Unit,
    modifier: Modifier = Modifier,
) {
    val options = state.value
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(OtSpace.s24)) {
        OtGroup(title = stringResource(Res.string.new_agent_where)) {
            if (options.computer != null) {
                NewAgentOptionRow(
                    option = NewAgentOption.Computer,
                    value = options.computer,
                    onOpen = onOpen,
                    isFirst = true,
                )
            }
            NewAgentOptionRow(
                option = NewAgentOption.Repo,
                value = options.folder ?: stringResource(Res.string.new_agent_choose),
                onOpen = onOpen,
                isFirst = options.computer == null,
            )
            NewAgentOptionRow(
                option = NewAgentOption.Branch,
                value = options.branch.ifBlank {
                    stringResource(
                        if (options.isInWorktree) {
                            Res.string.new_agent_worktree
                        } else {
                            Res.string.new_agent_checkout
                        },
                    )
                },
                onOpen = onOpen,
            )
        }
        OtGroup(title = stringResource(Res.string.new_agent_how)) {
            NewAgentOptionRow(
                option = NewAgentOption.Model,
                value = options.model.name,
                onOpen = onOpen,
                isFirst = true,
            )
            NewAgentOptionRow(
                option = NewAgentOption.Permission,
                value = stringResource(options.permissionMode.toTitle()),
                onOpen = onOpen,
            )
            NewAgentOptionRow(
                option = NewAgentOption.Account,
                value = options.account ?: stringResource(Res.string.new_agent_default_account),
                onOpen = onOpen,
            )
        }
    }
}

@Composable
private fun NewAgentOptionRow(
    option: NewAgentOption,
    value: String,
    onOpen: (NewAgentOption) -> Unit,
    isFirst: Boolean = false,
) {
    OtGroupRow(
        title = stringResource(option.toTitle()),
        icon = option.toIcon(),
        onClick = { onOpen(option) },
        value = value,
        isFirst = isFirst,
        isOpening = true,
    )
}

internal fun NewAgentOption.toTitle(): StringResource {
    return when (this) {
        NewAgentOption.Computer -> Res.string.new_agent_computer
        NewAgentOption.Repo -> Res.string.new_agent_repo
        NewAgentOption.Model -> Res.string.new_agent_model
        NewAgentOption.Permission -> Res.string.new_agent_permission
        NewAgentOption.Branch -> Res.string.new_agent_branch
        NewAgentOption.Account -> Res.string.new_agent_account
    }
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
