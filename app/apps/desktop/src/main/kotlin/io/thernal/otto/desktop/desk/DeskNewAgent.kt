package io.thernal.otto.desktop.desk

import io.thernal.otto.core.protocol.HubRepoDto

/**
 * A new agent before it opens. Its folder is the chosen [repo], else [path]. [account] is `null` while it is the
 * repo's own; [picker] is the option whose choices stand above the input. [opened] is the agent that started, until the
 * board lists it; [isSent] once a start was passed to another computer, which says when it opened.
 */
data class DeskNewAgent(
    val page: DeskPage.NewAgent? = null,
    val computers: List<DeskComputer> = emptyList(),
    val macId: String? = null,
    val repos: DeskRepos = DeskRepos.Loading,
    val repo: HubRepoDto? = null,
    val path: String? = null,
    val model: DeskModel = DeskModel.Opus,
    val permissionMode: DeskPermissionMode = DeskPermissionMode.Default,
    val place: DeskPlace = DeskPlace.Auto,
    val branch: String = "",
    val account: String? = null,
    val draft: String = "",
    val picker: DeskNewOption? = null,
    val isStarting: Boolean = false,
    val isCloning: Boolean = false,
    val isSent: Boolean = false,
    val opened: DeskAgentRef? = null,
    val notice: DeskNotice? = null,
) {
    val computer: DeskComputer? get() = computers.firstOrNull { it.id == macId }

    /** There is a computer to open on and a folder to open in, and nothing is on its way. */
    val canStart: Boolean
        get() = computer?.isOnline == true && (repo != null || path != null) &&
            !isStarting && !isCloning && !isSent && opened == null

    val offered: List<HubRepoDto> get() = (repos as? DeskRepos.Loaded)?.repos.orEmpty()

    /** The folder's name: the repo's, else the last part of the path. */
    val folderName: String? get() = repo?.name ?: path?.trimEnd('/')?.substringAfterLast('/')

    /** Whether it will work in a worktree of its own: as chosen, else when the repo has an agent already. */
    val isInWorktree: Boolean
        get() = when (place) {
            DeskPlace.Checkout -> false
            DeskPlace.Worktree -> true
            DeskPlace.Auto -> (repo?.path ?: path)?.let { homeRelative(it) } in computer?.workingIn.orEmpty()
        }

    /** The "/" menu's options for the draft: those it begins, none once it is more than a command's start. */
    val slashOptions: List<DeskNewOption>
        get() = if (draft.startsWith("/")) {
            DeskNewOption.entries.filter {
                it.command.startsWith(draft) && (it != DeskNewOption.Computer || computers.size > 1)
            }
        } else {
            emptyList()
        }

    /** What [option] can be set to, in the order it is chosen by index. */
    fun choiceValues(option: DeskNewOption): List<String> = when (option) {
        DeskNewOption.Computer -> computers.map { it.id }
        DeskNewOption.Repo -> offered.map { it.path }
        DeskNewOption.Model -> DeskModel.entries.map { it.name }
        DeskNewOption.Permission -> DeskPermissionMode.entries.map { it.name }
        DeskNewOption.Branch -> DeskPlace.entries.map { it.name }
        DeskNewOption.Account -> computer?.accounts.orEmpty()
    }

    fun chosenIndex(option: DeskNewOption): Int? {
        val chosen = when (option) {
            DeskNewOption.Computer -> macId
            DeskNewOption.Repo -> repo?.path
            DeskNewOption.Model -> model.name
            DeskNewOption.Permission -> permissionMode.name
            DeskNewOption.Branch -> place.name
            DeskNewOption.Account -> account ?: repo?.account
        }
        return choiceValues(option).indexOf(chosen).takeIf { it >= 0 }
    }
}
