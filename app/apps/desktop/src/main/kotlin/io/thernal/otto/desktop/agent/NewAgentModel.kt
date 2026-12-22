package io.thernal.otto.desktop.agent

import io.thernal.otto.core.daemon.CommandResult
import io.thernal.otto.core.protocol.AgentStartOutputDto
import io.thernal.otto.core.protocol.HubRepoDto
import io.thernal.otto.core.protocol.HubsListDto
import io.thernal.otto.desktop.desk.DeskAgentRef
import io.thernal.otto.desktop.desk.DeskComputer
import io.thernal.otto.desktop.desk.DeskModel
import io.thernal.otto.desktop.desk.DeskNewAgent
import io.thernal.otto.desktop.desk.DeskNewOption
import io.thernal.otto.desktop.desk.DeskNotice
import io.thernal.otto.desktop.desk.DeskPage
import io.thernal.otto.desktop.desk.DeskPermissionMode
import io.thernal.otto.desktop.desk.DeskPlace
import io.thernal.otto.desktop.desk.DeskRepos
import io.thernal.otto.desktop.desk.DeskRetry
import io.thernal.otto.desktop.desk.homeRelative
import io.thernal.otto.desktop.settings.DeskPreferences
import io.thernal.otto.desktop.settings.MemorySettingsStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.json.Json

/**
 * The new agent being written: its computer, the repos offered there (`hubsList`), the options chosen and the start
 * (`agentStart`), with the arguments the phone's commands carry and the model always among them. The permission mode
 * chosen last is kept in [preferences], and the next new chat opens with it.
 */
class NewAgentModel(
    private val preferences: DeskPreferences = DeskPreferences(MemorySettingsStore()),
    private val command: suspend (name: String, args: Map<String, String>) -> CommandResult,
) {
    private val mutable = MutableStateFlow(DeskNewAgent())
    private val json = Json { ignoreUnknownKeys = true }

    /** The current state. */
    val state: StateFlow<DeskNewAgent> = mutable.asStateFlow()

    /**
     * The new chat is shown: [page] names its computer and folder when it was opened from one. The same page keeps what
     * was chosen; the words written stay whatever page it is opened from; [computers] are as they are now.
     */
    suspend fun show(page: DeskPage.NewAgent, computers: List<DeskComputer>) {
        mutable.update {
            val chat = if (it.page == page) it else page.toNewAgent().copy(draft = it.draft)
            chat.copy(computers = computers)
        }
        if (state.value.macId == null) {
            val first = computers.firstOrNull { it.id == page.macId }
                ?: computers.firstOrNull { it.isOnline }
                ?: computers.firstOrNull()
            first?.let { choose(it.id, path = page.path, branch = page.branch) }
        }
        if (state.value.repos == DeskRepos.Loading) {
            readRepos()
        }
    }

    /** The computers changed while the page is open: their load and agents. */
    fun update(computers: List<DeskComputer>) {
        mutable.update { it.copy(computers = computers) }
    }

    /** Forgets the chat: its agent opened, or the page was left while a clone runs. */
    fun reset() {
        mutable.value = DeskNewAgent()
    }

    fun draft(text: String) {
        mutable.update { it.copy(draft = text, picker = null) }
    }

    fun branch(name: String) {
        mutable.update { it.copy(branch = name, place = if (name.isBlank()) DeskPlace.Auto else DeskPlace.Worktree) }
    }

    fun open(option: DeskNewOption) {
        mutable.update {
            it.copy(
                picker = option.takeIf { picked -> picked != it.picker },
                draft = if (it.slashOptions.isEmpty()) it.draft else "",
            )
        }
    }

    fun dismissPicker() {
        mutable.update { it.copy(picker = null) }
    }

    fun dismissNotice() {
        mutable.update { it.copy(notice = null) }
    }

    /** The choice at [index] of the raised option; another computer's repos are read next. */
    suspend fun choose(index: Int) {
        val current = state.value
        val option = current.picker ?: return
        val value = current.choiceValues(option).getOrNull(index) ?: return
        mutable.update { it.copy(picker = null) }
        when (option) {
            DeskNewOption.Computer -> if (value != current.macId) {
                // A folder and a branch named by the page are the first computer's alone.
                choose(value, path = null, branch = null)
                readRepos()
            }
            // The branch and the account belong to the repo they were chosen for.
            DeskNewOption.Repo -> mutable.update {
                it.copy(
                    repo = it.offered.firstOrNull { repo -> repo.path == value },
                    path = null,
                    branch = "",
                    place = DeskPlace.Auto,
                    account = null,
                )
            }
            DeskNewOption.Model -> mutable.update { it.copy(model = DeskModel.valueOf(value)) }
            DeskNewOption.Permission -> keep(DeskPermissionMode.valueOf(value))
            DeskNewOption.Branch -> mutable.update {
                val place = DeskPlace.valueOf(value)
                it.copy(place = place, branch = if (place == DeskPlace.Worktree) it.branch else "")
            }
            DeskNewOption.Account -> mutable.update { it.copy(account = value) }
        }
    }

    suspend fun retry() {
        mutable.update { it.copy(repos = DeskRepos.Loading) }
        readRepos()
    }

    suspend fun start() {
        val chat = state.value
        val macId = chat.macId ?: return
        if (!chat.canStart) {
            return
        }
        mutable.update { it.copy(isStarting = true, picker = null, notice = null) }
        val result = command("agentStart", chat.toArgs(macId))
        val output = (result as? CommandResult.Done)?.let {
            runCatching { json.decodeFromString(AgentStartOutputDto.serializer(), it.message) }.getOrNull()
        }
        // A reply for a chat that was left changes nothing of the one open now.
        mutable.update {
            if (it.page != chat.page || !it.isStarting) {
                return@update it
            }
            val done = it.copy(isStarting = false)
            val sessionId = output?.sessionId
            when {
                output == null -> done.copy(notice = notStarted(result))
                output.isCloning -> done.copy(isCloning = true, draft = "")
                sessionId != null -> done.copy(opened = DeskAgentRef(macId, sessionId), draft = "")
                else -> done.copy(isSent = true, draft = "")
            }
        }
    }

    private fun keep(mode: DeskPermissionMode) {
        preferences.update { copy(permissionMode = mode) }
        mutable.update { it.copy(permissionMode = mode) }
    }

    private fun choose(macId: String, path: String?, branch: String?) {
        mutable.update {
            it.copy(
                macId = macId,
                repos = DeskRepos.Loading,
                repo = null,
                path = path,
                branch = branch.orEmpty(),
                place = if (branch == null) DeskPlace.Auto else DeskPlace.Worktree,
                account = null,
                notice = null,
            )
        }
    }

    /** What the chat opens with; "Sonnet 5.5" is Sonnet, and a model not offered starts as a new agent does. */
    private fun DeskPage.NewAgent.toNewAgent() = DeskNewAgent(
        page = this,
        model = DeskModel.entries.firstOrNull { offered -> model?.contains(offered.arg, ignoreCase = true) == true }
            ?: DeskModel.Opus,
        permissionMode = preferences.settings.permissionMode,
    )

    private suspend fun readRepos() {
        val computer = state.value.computer?.takeIf { it.isOnline } ?: return
        // Through this computer's daemon, another computer's is asked over the relay.
        val result = command("hubsList", mapOf("macId" to computer.id))
        val list = (result as? CommandResult.Done)?.let {
            runCatching { json.decodeFromString(HubsListDto.serializer(), it.message).repos }.getOrNull()
        }
        mutable.update {
            when {
                it.macId != computer.id -> it
                list == null -> it.copy(repos = DeskRepos.Failed(reason(result, "The computer's list of repos is unreadable")))
                else -> it.offer(list)
            }
        }
    }

    private fun DeskNewAgent.offer(repos: List<HubRepoDto>): DeskNewAgent {
        val named = path
        val wanted = homeRelative(named ?: computer?.latestRepo.orEmpty())
        val found = repos.firstOrNull { homeRelative(it.path) == wanted }
            ?: repos.firstOrNull().takeIf { named == null }
        return copy(repos = DeskRepos.Loaded(repos), repo = repo ?: found)
    }

    /** Only what was chosen, beside the computer, the repo and the model the chat shows. */
    private fun DeskNewAgent.toArgs(macId: String): Map<String, String> = buildMap {
        put("macId", macId)
        val named = repo
        if (named != null) {
            put("repo", named.name)
        } else {
            path?.let { put("path", it) }
        }
        put("model", model.arg)
        permissionMode.arg?.let { put("permissionMode", it) }
        when (place) {
            DeskPlace.Auto -> Unit
            DeskPlace.Checkout -> put("where", "checkout")
            DeskPlace.Worktree -> put("where", "worktree")
        }
        val branchName = branch.trim()
        if (place != DeskPlace.Checkout && branchName.isNotEmpty()) {
            put("branch", branchName)
        }
        account?.let { put("account", it) }
        // A draft that only opens the "/" menu is no message.
        val message = if (slashOptions.isEmpty()) draft.trim() else ""
        if (message.isNotEmpty()) {
            put("message", message)
        }
    }

    private fun notStarted(result: CommandResult) = DeskNotice(
        text = "Not started — ${reason(result, "the computer's answer is unreadable")}",
        isError = true,
        retry = DeskRetry.None,
    )

    private fun reason(result: CommandResult, unreadable: String): String = when (result) {
        is CommandResult.Done -> unreadable
        is CommandResult.Failed -> result.reason.ifBlank { "no answer" }
    }
}
