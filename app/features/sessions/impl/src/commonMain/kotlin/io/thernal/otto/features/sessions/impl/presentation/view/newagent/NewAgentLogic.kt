package io.thernal.otto.features.sessions.impl.presentation.view.newagent

import io.thernal.otto.core.domain.safecall.safeCall
import io.thernal.otto.core.presentation.api.logic.Logic
import io.thernal.otto.core.presentation.api.logic.slice.Slice
import io.thernal.otto.core.presentation.api.store.scope.StoreScope
import io.thernal.otto.core.presentation.api.store.scope.launch
import io.thernal.otto.core.presentation.api.store.scope.observe
import io.thernal.otto.core.presentation.api.store.scope.observeWhileSubscribed
import io.thernal.otto.core.presentation.api.store.scope.setState
import io.thernal.otto.core.presentation.api.string.UiString
import io.thernal.otto.core.presentation.api.string.ui
import io.thernal.otto.features.sessions.api.domain.model.AgentHub
import io.thernal.otto.features.sessions.api.domain.model.LiveSession
import io.thernal.otto.features.sessions.api.domain.model.Mac
import io.thernal.otto.features.sessions.api.domain.model.MachineLoad
import io.thernal.otto.features.sessions.impl.domain.model.AgentStartModel
import io.thernal.otto.features.sessions.impl.domain.model.AgentStartPermissionMode
import io.thernal.otto.features.sessions.impl.domain.model.AgentStartPlace
import io.thernal.otto.features.sessions.impl.domain.repository.DraftRepository
import io.thernal.otto.features.sessions.impl.domain.repository.PermissionModeRepository
import io.thernal.otto.features.sessions.impl.domain.repository.SessionRepository
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.contract.NewAgentEffect
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.contract.NewAgentIntent
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.contract.NewAgentState
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.folder.NewAgentFoldersLogic
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.folder.contract.NewAgentFoldersEffect
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.folder.contract.NewAgentFoldersIntent
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.mapper.toAgentStart
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.mapper.toChoiceValues
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.mapper.toRepos
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.mapper.toSlashOptions
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.model.NewAgentComputer
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.model.NewAgentOption
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.model.NewAgentRepos
import kotlin.time.Clock
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableSet
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import otto.features.sessions.impl.generated.resources.Res
import otto.features.sessions.impl.generated.resources.sessions_not_sent

/**
 * A new agent's chat: its computer — the one named, else the first online — the repos that computer offers, the
 * options chosen, and the start once the owner is checked. The repo opens on the one at [path] when it is named, else
 * on the one the computer's latest agent works in, else the first. The permission mode is the one chosen last; the
 * message typed and not sent is there again when a new agent's chat is next opened ([DraftRepository]).
 */
internal class NewAgentLogic(
    private val path: String?,
    private val sessionRepository: SessionRepository,
    private val permissionModeRepository: PermissionModeRepository,
    private val draftRepository: DraftRepository,
    private val clock: Clock = Clock.System,
) : Logic<NewAgentState, NewAgentIntent, NewAgentEffect> {
    private typealias Scope = StoreScope<NewAgentState, NewAgentEffect>

    private val folders = Slice(
        logic = NewAgentFoldersLogic(sessionRepository = sessionRepository),
        get = NewAgentState::folders,
        set = { folders -> copy(folders = folders) },
        onEffect = { effect: NewAgentFoldersEffect ->
            when (effect) {
                is NewAgentFoldersEffect.Chosen -> settle(path = effect.path, isNew = effect.isNew)
            }
        },
    )

    private var sessions: List<LiveSession> = emptyList()
    private var loads: List<MachineLoad> = emptyList()
    private var reading: String? = null

    override fun Scope.onStart() {
        folders.attach(this)
        val kept = draftRepository.draft(DRAFT_KEY)
        if (kept.isNotEmpty() && state.draft.isEmpty()) {
            setState { copy(draft = kept) }
        }
        observe(states.map { screen -> screen.draft }.distinctUntilChanged()) { draft ->
            draftRepository.setDraft(key = DRAFT_KEY, text = draft)
        }
        observeWhileSubscribed(permissionModeRepository.permissionMode()) { mode ->
            setState { copy(permissionMode = mode) }
        }
        observeWhileSubscribed(sessionRepository.sessions()) { all ->
            sessions = all
            setState { copy(workingIn = workingIn(macId)) }
        }
        observeWhileSubscribed(sessionRepository.loads()) { all ->
            loads = all
            setState { copy(load = load(macId)) }
        }
        observeWhileSubscribed(sessionRepository.macs()) { macs ->
            val computers = macs.map { mac -> mac.toComputer() }.toImmutableList()
            setState { copy(computers = computers) }
            if (state.macId == null) {
                val first = computers.firstOrNull { computer -> computer.isOnline } ?: computers.firstOrNull()
                first?.let { computer -> choose(computer.id) }
            } else if (state.repos == NewAgentRepos.Loading) {
                readRepos()
            }
        }
    }

    override fun Scope.onIntent(intent: NewAgentIntent) {
        when (intent) {
            is NewAgentIntent.Draft -> setState { copy(draft = intent.text, picker = null) }

            is NewAgentIntent.Branch -> setState {
                copy(
                    branch = intent.name,
                    place = if (intent.name.isBlank()) {
                        AgentStartPlace.Auto
                    } else {
                        AgentStartPlace.Worktree
                    },
                )
            }

            is NewAgentIntent.Open -> setState {
                copy(
                    picker = intent.option.takeIf { option -> option != picker },
                    draft = if (toSlashOptions().isEmpty()) {
                        draft
                    } else {
                        ""
                    },
                )
            }

            is NewAgentIntent.Choose -> pick(intent.index)

            NewAgentIntent.Browse -> state.macId?.let { macId ->
                setState { copy(picker = null) }
                folders.postIntent(NewAgentFoldersIntent.Open(macId = macId))
            }

            is NewAgentIntent.Folders -> folders.postIntent(intent.intent)

            NewAgentIntent.Dismiss -> setState { copy(picker = null) }

            NewAgentIntent.Retry -> {
                setState { copy(repos = NewAgentRepos.Loading) }
                readRepos()
            }

            NewAgentIntent.Start -> {
                val computer = state.computer
                if (state.canStart && computer != null) {
                    emit(NewAgentEffect.Check(computer = computer.name))
                }
            }

            NewAgentIntent.Confirmed -> start()
        }
    }

    private fun Scope.pick(index: Int) {
        val option = state.picker ?: return
        val value = state.toChoiceValues(option).getOrNull(index) ?: return
        setState { copy(picker = null) }
        when (option) {
            NewAgentOption.Computer -> if (value != state.macId) {
                choose(value)
            }

            NewAgentOption.Repo -> settle(path = value, isNew = false)

            NewAgentOption.Model -> setState { copy(model = AgentStartModel.valueOf(value)) }

            NewAgentOption.Permission -> keep(AgentStartPermissionMode.valueOf(value))

            NewAgentOption.Branch -> setState {
                val chosen = AgentStartPlace.valueOf(value)
                copy(
                    place = chosen,
                    branch = if (chosen == AgentStartPlace.Worktree) {
                        branch
                    } else {
                        ""
                    },
                )
            }

            NewAgentOption.Account -> setState { copy(account = value) }
        }
    }

    /** The agent works at [path]: a hub's repo when one is there. */
    private fun Scope.settle(
        path: String,
        isNew: Boolean,
    ) {
        setState {
            val known = toRepos().firstOrNull { repo -> repo.path == path }
            // The branch and the account belong to the repo they were chosen for.
            copy(
                repo = known,
                path = path.takeIf { known == null },
                isNew = isNew && known == null,
                branch = "",
                place = AgentStartPlace.Auto,
                account = null,
            )
        }
    }

    private fun Scope.keep(mode: AgentStartPermissionMode) {
        setState { copy(permissionMode = mode) }
        launch { permissionModeRepository.setPermissionMode(mode) }
    }

    /** Another computer: its own repos and accounts; a folder named by the route stays only on the first. */
    private fun Scope.choose(macId: String) {
        val isFirst = state.macId == null
        setState {
            copy(
                macId = macId,
                repos = NewAgentRepos.Loading,
                repo = null,
                path = this@NewAgentLogic.path.takeIf { isFirst },
                isNew = false,
                // As the folder, a branch the route names is the first computer's alone.
                branch = if (isFirst) {
                    branch
                } else {
                    ""
                },
                place = if (isFirst) {
                    place
                } else {
                    AgentStartPlace.Auto
                },
                account = null,
                workingIn = workingIn(macId),
                load = load(macId),
            )
        }
        readRepos()
    }

    private fun Scope.readRepos() {
        val computer = state.computer?.takeIf { computer -> computer.isOnline } ?: return
        if (reading == computer.id) {
            return
        }
        reading = computer.id
        launch {
            safeCall { sessionRepository.hubs(computer.id) }
                .onSuccess { repos ->
                    if (state.macId == computer.id) {
                        offer(repos)
                    }
                }
                .onFailure { error ->
                    if (state.macId == computer.id) {
                        setState { copy(repos = NewAgentRepos.Failed(reason = error.toReason())) }
                    }
                }
            if (reading == computer.id) {
                reading = null
            }
        }
    }

    private fun Scope.offer(repos: List<AgentHub>) {
        val latest = sessions
            .filter { session -> session.macId == state.macId }
            .maxByOrNull { session -> session.updatedAt }
            ?.repo
            ?.path
        setState {
            val named = path
            val offered = if (named != null) {
                repos.firstOrNull { repo -> repo.path == named }
            } else {
                repos.firstOrNull { repo -> repo.path == latest } ?: repos.firstOrNull()
            }
            copy(repos = NewAgentRepos.Loaded(repos = repos.toImmutableList()), repo = repo ?: offered)
        }
    }

    private fun Scope.start() {
        val macId = state.macId ?: return
        if (!state.canStart) {
            return
        }
        val start = state.toAgentStart()
        setState { copy(isStarting = true, picker = null) }
        launch {
            safeCall { sessionRepository.startAgent(macId = macId, start = start) }
                .onSuccess { started ->
                    val sessionId = started.sessionId
                    // Started: the message went with it.
                    setState { copy(draft = "") }
                    when {
                        started.isCloning -> setState { copy(isCloning = true) }
                        sessionId != null -> emit(NewAgentEffect.Opened(macId = macId, sessionId = sessionId))
                        else -> emit(NewAgentEffect.Left)
                    }
                }
                .onFailure { error -> emit(NewAgentEffect.Failed(reason = error.toReason())) }
            setState { copy(isStarting = false) }
        }
    }

    private fun workingIn(macId: String?): ImmutableSet<String> {
        return sessions
            .filter { session -> session.macId == macId }
            .mapNotNull { session -> session.repo?.path }
            .toImmutableSet()
    }

    private fun load(macId: String?): MachineLoad? {
        return loads.firstOrNull { load -> load.macId == macId }
    }

    private fun Mac.toComputer(): NewAgentComputer {
        return NewAgentComputer(
            id = id,
            name = name,
            isOnline = isOnline(now = clock.now()),
            accounts = aliases.keys.sorted().toImmutableList(),
        )
    }
}

private fun Throwable.toReason(): UiString {
    return message?.ui() ?: Res.string.sessions_not_sent.ui()
}

/** Where a new agent's message waits: one for every new agent's chat, whatever computer or repo it opens on. */
private const val DRAFT_KEY = "new-agent"
