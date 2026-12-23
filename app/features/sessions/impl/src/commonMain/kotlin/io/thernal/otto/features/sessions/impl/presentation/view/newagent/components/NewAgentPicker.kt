package io.thernal.otto.features.sessions.impl.presentation.view.newagent.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.composables.icons.lucide.FolderPlus
import com.composables.icons.lucide.Lucide
import io.thernal.otto.core.designsystem.components.choices.DsChoice
import io.thernal.otto.core.designsystem.components.choices.DsChoices
import io.thernal.otto.core.designsystem.components.choices.DsChoicesCallbacks
import io.thernal.otto.core.designsystem.components.field.DsTextField
import io.thernal.otto.core.designsystem.components.field.DsTextFieldKind
import io.thernal.otto.core.designsystem.components.ot.OtButton
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import io.thernal.otto.features.sessions.impl.domain.model.AgentStartPermissionMode
import io.thernal.otto.features.sessions.impl.domain.model.AgentStartPlace
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.mapper.toDetail
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.mapper.toTitle
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.model.NewAgentOption
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import otto.features.sessions.impl.generated.resources.Res
import otto.features.sessions.impl.generated.resources.new_agent_account
import otto.features.sessions.impl.generated.resources.new_agent_branch
import otto.features.sessions.impl.generated.resources.new_agent_branch_name
import otto.features.sessions.impl.generated.resources.new_agent_checkout
import otto.features.sessions.impl.generated.resources.new_agent_cloned_first
import otto.features.sessions.impl.generated.resources.new_agent_computer
import otto.features.sessions.impl.generated.resources.new_agent_model
import otto.features.sessions.impl.generated.resources.new_agent_not_online
import otto.features.sessions.impl.generated.resources.new_agent_online
import otto.features.sessions.impl.generated.resources.new_agent_other_folder
import otto.features.sessions.impl.generated.resources.new_agent_permission
import otto.features.sessions.impl.generated.resources.new_agent_picker_close
import otto.features.sessions.impl.generated.resources.new_agent_place_auto
import otto.features.sessions.impl.generated.resources.new_agent_place_auto_text
import otto.features.sessions.impl.generated.resources.new_agent_repo
import otto.features.sessions.impl.generated.resources.new_agent_worktree
import otto.features.sessions.impl.generated.resources.new_agent_worktree_text

/** An option's choices, rising above the keys; the branch's take a name of one's own too. */
@Composable
internal fun NewAgentPicker(
    state: State<NewAgentPickerState?>,
    callbacks: NewAgentPickerCallbacks,
    modifier: Modifier = Modifier,
) {
    val picker = state.value ?: return
    val title = stringResource(picker.option.toTitle())

    Column(modifier = modifier) {
        DsChoices(
            question = title,
            choices = picker.toChoices(),
            selected = picker.selected,
            pickLabel = "",
            callbacks = DsChoicesCallbacks(onSelect = callbacks.onChoose, onEscape = callbacks.onDismiss),
            escapeLabel = stringResource(Res.string.new_agent_picker_close),
        )
        if (picker.option == NewAgentOption.Repo) {
            OtButton(
                label = stringResource(Res.string.new_agent_other_folder),
                onClick = callbacks.onBrowse,
                modifier = Modifier.fillMaxWidth().padding(horizontal = DsTheme.space.gutter),
                icon = Lucide.FolderPlus,
            )
        }
        if (picker.option == NewAgentOption.Branch) {
            val branch = remember(state) { derivedStateOf { state.value?.branch.orEmpty() } }
            DsTextField(
                text = branch,
                onChange = callbacks.onBranch,
                modifier = Modifier.padding(horizontal = DsTheme.space.gutter),
                label = stringResource(Res.string.new_agent_branch_name),
                kind = DsTextFieldKind.Path,
            )
        }
    }
}

@Composable
private fun NewAgentPickerState.toChoices(): ImmutableList<DsChoice> {
    return values.map { value ->
        when (option) {
            NewAgentOption.Computer -> {
                val computer = computers.firstOrNull { computer -> computer.id == value }
                DsChoice(
                    text = computer?.name ?: value,
                    detail = stringResource(
                        if (computer?.isOnline == true) {
                            Res.string.new_agent_online
                        } else {
                            Res.string.new_agent_not_online
                        },
                    ),
                )
            }

            NewAgentOption.Repo -> {
                val repo = repos.firstOrNull { repo -> repo.path == value }
                DsChoice(
                    text = repo?.name ?: value,
                    detail = if (repo?.isPresent == false) {
                        stringResource(Res.string.new_agent_cloned_first, value)
                    } else {
                        value
                    },
                )
            }

            NewAgentOption.Model, NewAgentOption.Account -> DsChoice(text = value)

            NewAgentOption.Permission -> AgentStartPermissionMode.valueOf(value).toChoice()

            NewAgentOption.Branch -> AgentStartPlace.valueOf(value).toChoice()
        }
    }
        .toImmutableList()
}

@Composable
private fun AgentStartPermissionMode.toChoice(): DsChoice {
    return DsChoice(text = stringResource(toTitle()), detail = stringResource(toDetail()))
}

@Composable
private fun AgentStartPlace.toChoice(): DsChoice {
    return when (this) {
        AgentStartPlace.Auto -> DsChoice(
            text = stringResource(Res.string.new_agent_place_auto),
            detail = stringResource(Res.string.new_agent_place_auto_text),
        )

        AgentStartPlace.Checkout -> DsChoice(text = stringResource(Res.string.new_agent_checkout))

        AgentStartPlace.Worktree -> DsChoice(
            text = stringResource(Res.string.new_agent_worktree),
            detail = stringResource(Res.string.new_agent_worktree_text),
        )
    }
}

private fun NewAgentOption.toTitle(): StringResource {
    return when (this) {
        NewAgentOption.Computer -> Res.string.new_agent_computer
        NewAgentOption.Repo -> Res.string.new_agent_repo
        NewAgentOption.Model -> Res.string.new_agent_model
        NewAgentOption.Permission -> Res.string.new_agent_permission
        NewAgentOption.Branch -> Res.string.new_agent_branch
        NewAgentOption.Account -> Res.string.new_agent_account
    }
}
