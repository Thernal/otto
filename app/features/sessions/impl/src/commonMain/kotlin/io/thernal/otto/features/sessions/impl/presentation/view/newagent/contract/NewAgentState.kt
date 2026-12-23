package io.thernal.otto.features.sessions.impl.presentation.view.newagent.contract

import androidx.compose.runtime.Immutable
import io.thernal.otto.features.sessions.api.domain.model.AgentHub
import io.thernal.otto.features.sessions.api.domain.model.MachineLoad
import io.thernal.otto.features.sessions.impl.domain.model.AgentStartModel
import io.thernal.otto.features.sessions.impl.domain.model.AgentStartPermissionMode
import io.thernal.otto.features.sessions.impl.domain.model.AgentStartPlace
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.folder.contract.NewAgentFoldersState
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.model.NewAgentComputer
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.model.NewAgentOption
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.model.NewAgentRepos
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf

/**
 * A new agent before it opens. Its folder is the chosen [repo], else [path], made first when it [isNew];
 * [folders] is the look for one. [account] is `null` while it is the
 * repo's own. [picker] is the option whose choices stand above the input; [workingIn] are the repo paths that have an
 * agent on the chosen computer already.
 */
@Immutable
data class NewAgentState(
    val computers: ImmutableList<NewAgentComputer> = persistentListOf(),
    val macId: String? = null,
    val repos: NewAgentRepos = NewAgentRepos.Loading,
    val repo: AgentHub? = null,
    val path: String? = null,
    val isNew: Boolean = false,
    val model: AgentStartModel = AgentStartModel.Opus,
    val permissionMode: AgentStartPermissionMode = AgentStartPermissionMode.Default,
    val place: AgentStartPlace = AgentStartPlace.Auto,
    val branch: String = "",
    val account: String? = null,
    val draft: String = "",
    val picker: NewAgentOption? = null,
    val workingIn: ImmutableSet<String> = persistentSetOf(),
    val load: MachineLoad? = null,
    val isStarting: Boolean = false,
    val isCloning: Boolean = false,
    val folders: NewAgentFoldersState = NewAgentFoldersState(),
) {
    val computer: NewAgentComputer?
        get() = computers.firstOrNull { computer -> computer.id == macId }

    /** There is a computer to open on and a folder to open in, and nothing is on its way. */
    val canStart: Boolean
        get() = computer?.isOnline == true && (repo != null || path != null) && !isStarting && !isCloning
}
