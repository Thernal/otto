package io.thernal.otto.features.sessions.impl.presentation.view.newagent.preview

import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import io.thernal.otto.features.sessions.api.domain.model.AgentHub
import io.thernal.otto.features.sessions.api.domain.model.MachineLoad
import io.thernal.otto.features.sessions.api.domain.model.ResourceSlot
import io.thernal.otto.features.sessions.impl.domain.model.AgentFolder
import io.thernal.otto.features.sessions.impl.domain.model.AgentFolders
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.contract.NewAgentState
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.folder.contract.NewAgentFoldersState
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.model.NewAgentComputer
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.model.NewAgentOption
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.model.NewAgentRepos
import kotlinx.collections.immutable.persistentListOf

internal class NewAgentStatePreviewProvider : PreviewParameterProvider<NewAgentState> {
    private val repo = AgentHub(
        hub = "Otto",
        name = "Otto · app",
        path = "~/Desktop/Projects/Otto/app",
        remote = null,
        isPresent = true,
        account = "personal",
    )
    private val start = NewAgentState(
        computers = persistentListOf(
            NewAgentComputer(id = "m1", name = "Quiet Heron", isOnline = true, accounts = persistentListOf("personal")),
        ),
        macId = "m1",
        repos = NewAgentRepos.Loaded(repos = persistentListOf(repo)),
        repo = repo,
    )

    override val values = sequenceOf(
        start,
        start.copy(draft = "Make the archive open without a network"),
        start.copy(picker = NewAgentOption.Repo),
        start.copy(folders = FOLDERS),
        start.copy(picker = NewAgentOption.Branch),
        start.copy(
            repo = repo.copy(name = "Recipes", isPresent = false, remote = "github.com/Thernal/recipes"),
            load = MachineLoad(
                macId = "m1",
                budget = 8,
                used = 9,
                holders = emptyList(),
                queue = emptyList(),
                memory = null,
                buildSlot = ResourceSlot(holder = null, since = null, waiting = 0),
                updatedAt = null,
            ),
        ),
    )
}

private val FOLDERS = NewAgentFoldersState(
    macId = "m1",
    folders = AgentFolders(
        path = "~/code",
        parent = "~",
        folders = listOf(
            AgentFolder(name = "atlas", isRepo = true),
            AgentFolder(name = "drafts", isRepo = false),
            AgentFolder(name = "recipes", isRepo = true),
        ),
        isCut = false,
    ),
)
