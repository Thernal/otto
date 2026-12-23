package io.thernal.otto.features.sessions.impl.presentation.view.newagent.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.FolderPlus
import com.composables.icons.lucide.GitBranch
import com.composables.icons.lucide.Lucide
import io.thernal.otto.core.designsystem.components.ot.OtField
import io.thernal.otto.core.designsystem.components.ot.OtIcon
import io.thernal.otto.core.designsystem.components.ot.OtMenu
import io.thernal.otto.core.designsystem.components.ot.OtRow
import io.thernal.otto.core.designsystem.components.ot.otTopRule
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.features.sessions.impl.domain.model.AgentStartPermissionMode
import io.thernal.otto.features.sessions.impl.domain.model.AgentStartPlace
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.mapper.toDetail
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.mapper.toTitle
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.model.NewAgentOption
import org.jetbrains.compose.resources.stringResource
import otto.features.sessions.impl.generated.resources.Res
import otto.features.sessions.impl.generated.resources.new_agent_branch_name
import otto.features.sessions.impl.generated.resources.new_agent_checkout
import otto.features.sessions.impl.generated.resources.new_agent_cloned_first
import otto.features.sessions.impl.generated.resources.new_agent_not_online
import otto.features.sessions.impl.generated.resources.new_agent_online
import otto.features.sessions.impl.generated.resources.new_agent_other_folder
import otto.features.sessions.impl.generated.resources.new_agent_place_auto
import otto.features.sessions.impl.generated.resources.new_agent_place_auto_text
import otto.features.sessions.impl.generated.resources.new_agent_worktree
import otto.features.sessions.impl.generated.resources.new_agent_worktree_text

/** An option's choices in a sheet, the one it has checked; the project's take another folder, the branch's a name. */
@Composable
internal fun NewAgentPicker(
    state: State<NewAgentPickerState?>,
    callbacks: NewAgentPickerCallbacks,
) {
    val picker = state.value ?: return
    OtMenu(at = IntOffset.Zero, onDismiss = callbacks.onDismiss, whose = stringResource(picker.option.toTitle())) {
        Column(
            modifier = Modifier
                .weight(weight = 1f, fill = false)
                .verticalScroll(rememberScrollState()),
        ) {
            picker.toChoices().forEachIndexed { index, choice ->
                val isChosen = index == picker.selected
                OtRow(
                    title = choice.text,
                    line = choice.detail,
                    onClick = { callbacks.onChoose(index) },
                    isMedium = isChosen,
                    end = if (isChosen) {
                        { OtIcon(icon = Lucide.Check, tint = OtTheme.colors.interactive01) }
                    } else {
                        null
                    },
                    modifier = Modifier.semantics { selected = isChosen },
                )
            }
        }
        if (picker.option == NewAgentOption.Repo) {
            OtRow(
                title = stringResource(Res.string.new_agent_other_folder),
                onClick = callbacks.onBrowse,
                lead = { OtIcon(icon = Lucide.FolderPlus) },
                modifier = Modifier.padding(top = OtSpace.s4).otTopRule(OtTheme.colors.border01),
            )
        }
        if (picker.option == NewAgentOption.Branch) {
            OtField(
                value = picker.branch,
                onValue = callbacks.onBranch,
                placeholder = stringResource(Res.string.new_agent_branch_name),
                icon = Lucide.GitBranch,
                onEnter = callbacks.onDismiss,
                modifier = Modifier.fillMaxWidth().padding(horizontal = OtSpace.s8, vertical = OtSpace.s8),
            )
        }
    }
}

@Composable
private fun NewAgentPickerState.toChoices(): List<NewAgentChoice> {
    return values.map { value ->
        when (option) {
            NewAgentOption.Computer -> {
                val computer = computers.firstOrNull { computer -> computer.id == value }
                NewAgentChoice(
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
                NewAgentChoice(
                    text = repo?.name ?: value,
                    detail = if (repo?.isPresent == false) {
                        stringResource(Res.string.new_agent_cloned_first, value)
                    } else {
                        value
                    },
                )
            }

            NewAgentOption.Model, NewAgentOption.Account -> NewAgentChoice(text = value)

            NewAgentOption.Permission -> AgentStartPermissionMode.valueOf(value).toChoice()

            NewAgentOption.Branch -> AgentStartPlace.valueOf(value).toChoice()
        }
    }
}

@Composable
private fun AgentStartPermissionMode.toChoice(): NewAgentChoice {
    return NewAgentChoice(text = stringResource(toTitle()), detail = stringResource(toDetail()))
}

@Composable
private fun AgentStartPlace.toChoice(): NewAgentChoice {
    return when (this) {
        AgentStartPlace.Auto -> NewAgentChoice(
            text = stringResource(Res.string.new_agent_place_auto),
            detail = stringResource(Res.string.new_agent_place_auto_text),
        )

        AgentStartPlace.Checkout -> NewAgentChoice(text = stringResource(Res.string.new_agent_checkout))

        AgentStartPlace.Worktree -> NewAgentChoice(
            text = stringResource(Res.string.new_agent_worktree),
            detail = stringResource(Res.string.new_agent_worktree_text),
        )
    }
}

private class NewAgentChoice(
    val text: String,
    val detail: String? = null,
)
