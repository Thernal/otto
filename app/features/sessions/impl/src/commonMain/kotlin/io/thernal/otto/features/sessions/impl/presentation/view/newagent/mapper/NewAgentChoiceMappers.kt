package io.thernal.otto.features.sessions.impl.presentation.view.newagent.mapper

import io.thernal.otto.features.sessions.api.domain.model.AgentHub
import io.thernal.otto.features.sessions.impl.domain.model.AgentStartModel
import io.thernal.otto.features.sessions.impl.domain.model.AgentStartPermissionMode
import io.thernal.otto.features.sessions.impl.domain.model.AgentStartPlace
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.contract.NewAgentState
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.model.NewAgentOption
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.model.NewAgentRepos

/**
 * What [option] can be set to, in the order it is chosen by index; [chosen] is the row it has now.
 */
internal fun NewAgentState.toChoiceValues(option: NewAgentOption): List<String> {
    return when (option) {
        NewAgentOption.Computer -> computers.map { computer -> computer.id }
        NewAgentOption.Repo -> toRepos().map { repo -> repo.path }
        NewAgentOption.Model -> AgentStartModel.entries.map { model -> model.name }
        NewAgentOption.Permission -> AgentStartPermissionMode.entries.map { mode -> mode.name }
        NewAgentOption.Branch -> AgentStartPlace.entries.map { place -> place.name }
        NewAgentOption.Account -> computer?.accounts.orEmpty()
    }
}

internal fun NewAgentState.toChosenIndex(option: NewAgentOption): Int? {
    val chosen = when (option) {
        NewAgentOption.Computer -> macId
        NewAgentOption.Repo -> repo?.path
        NewAgentOption.Model -> model.name
        NewAgentOption.Permission -> permissionMode.name
        NewAgentOption.Branch -> place.name
        NewAgentOption.Account -> account ?: repo?.account
    }
    return toChoiceValues(option).indexOf(chosen).takeIf { index -> index >= 0 }
}

internal fun NewAgentState.toRepos(): List<AgentHub> {
    return (repos as? NewAgentRepos.Loaded)?.repos.orEmpty()
}

/** The "/" menu's options for the draft: those it begins, none once it is more than a command's start. */
internal fun NewAgentState.toSlashOptions(): List<NewAgentOption> {
    if (!draft.startsWith("/")) {
        return emptyList()
    }
    return NewAgentOption.entries.filter { option ->
        option.command.startsWith(draft) && (option != NewAgentOption.Computer || computers.size > 1)
    }
}

/** Whether it will work in a worktree of its own: as chosen, else when the repo has an agent already. */
internal fun NewAgentState.isInWorktree(): Boolean {
    return when (place) {
        AgentStartPlace.Checkout -> false
        AgentStartPlace.Worktree -> true
        AgentStartPlace.Auto -> repo?.path ?: path in workingIn
    }
}

/** The folder's name: the repo's, else the last part of the path. */
internal fun NewAgentState.toFolderName(): String? {
    return repo?.name ?: path?.trimEnd('/')?.substringAfterLast('/')
}
