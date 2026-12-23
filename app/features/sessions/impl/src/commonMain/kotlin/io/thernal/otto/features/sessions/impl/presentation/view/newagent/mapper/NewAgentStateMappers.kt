package io.thernal.otto.features.sessions.impl.presentation.view.newagent.mapper

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import io.thernal.otto.core.presentation.api.compose.state.select
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.components.NewAgentInputState
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.components.NewAgentOptionsState
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.components.NewAgentPickerState
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.contract.NewAgentState
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.folder.contract.NewAgentFoldersState
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.model.NewAgentNews
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList

@Composable
internal fun State<NewAgentState>.toNewsState(): State<ImmutableList<NewAgentNews>> {
    return select { screen -> screen.toNews().toImmutableList() }
}

@Composable
internal fun State<NewAgentState>.toPickerState(): State<NewAgentPickerState?> {
    return select { screen ->
        val option = screen.picker ?: return@select null
        NewAgentPickerState(
            option = option,
            values = screen.toChoiceValues(option).toImmutableList(),
            selected = screen.toChosenIndex(option),
            computers = screen.computers,
            repos = screen.toRepos().toImmutableList(),
            branch = screen.branch,
        )
    }
}

@Composable
internal fun State<NewAgentState>.toOptionsState(): State<NewAgentOptionsState> {
    return select { screen ->
        NewAgentOptionsState(
            computer = screen.computer?.name.takeIf { screen.computers.size > 1 },
            folder = screen.toFolderName(),
            model = screen.model,
            permissionMode = screen.permissionMode,
            branch = screen.branch,
            isInWorktree = screen.isInWorktree(),
            account = screen.account ?: screen.repo?.account,
            slash = screen.toSlashOptions().toImmutableList(),
        )
    }
}

@Composable
internal fun State<NewAgentState>.toDraft(): State<String> {
    return select { screen -> screen.draft }
}

@Composable
internal fun State<NewAgentState>.toFoldersState(): State<NewAgentFoldersState> {
    return select { screen -> screen.folders }
}

@Composable
internal fun State<NewAgentState>.toInputState(): State<NewAgentInputState> {
    return select { screen ->
        NewAgentInputState(canStart = screen.canStart, isStarting = screen.isStarting)
    }
}
