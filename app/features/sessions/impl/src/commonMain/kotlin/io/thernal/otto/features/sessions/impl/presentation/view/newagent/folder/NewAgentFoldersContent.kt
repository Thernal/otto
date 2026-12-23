package io.thernal.otto.features.sessions.impl.presentation.view.newagent.folder

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import com.composables.icons.lucide.Folder
import com.composables.icons.lucide.FolderGit2
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.X
import io.thernal.otto.core.designsystem.components.field.DsTextField
import io.thernal.otto.core.designsystem.components.ot.OtAppBar
import io.thernal.otto.core.designsystem.components.ot.OtButton
import io.thernal.otto.core.designsystem.components.ot.OtEmphasis
import io.thernal.otto.core.designsystem.components.ot.OtIcon
import io.thernal.otto.core.designsystem.components.ot.OtIconButton
import io.thernal.otto.core.designsystem.components.ot.OtRow
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.presentation.api.string.resolve
import io.thernal.otto.features.sessions.impl.domain.model.AgentFolder
import io.thernal.otto.features.sessions.impl.domain.model.AgentFolders
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.folder.contract.NewAgentFoldersIntent
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.folder.contract.NewAgentFoldersState
import org.jetbrains.compose.resources.stringResource
import otto.features.sessions.impl.generated.resources.Res
import otto.features.sessions.impl.generated.resources.new_agent_folder_use
import otto.features.sessions.impl.generated.resources.new_agent_folders
import otto.features.sessions.impl.generated.resources.new_agent_folders_cut
import otto.features.sessions.impl.generated.resources.new_agent_folders_empty
import otto.features.sessions.impl.generated.resources.new_agent_folders_reading
import otto.features.sessions.impl.generated.resources.new_agent_picker_close
import otto.features.sessions.impl.generated.resources.new_agent_project_create
import otto.features.sessions.impl.generated.resources.new_agent_project_name
import otto.features.sessions.impl.generated.resources.new_agent_retry

/** The folders of a computer: a tap goes into one; below, the folder shown is taken, or a new project made in it. */
@Composable
internal fun NewAgentFoldersContent(
    state: State<NewAgentFoldersState>,
    onIntent: (NewAgentFoldersIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val screen = state.value
    val folders = screen.folders
    Column(modifier = modifier.fillMaxSize().imePadding().navigationBarsPadding()) {
        OtAppBar(
            title = folders?.path ?: stringResource(Res.string.new_agent_folders),
            onBack = { onIntent(NewAgentFoldersIntent.Up) },
            end = {
                OtIconButton(
                    icon = Lucide.X,
                    label = stringResource(Res.string.new_agent_picker_close),
                    onClick = { onIntent(NewAgentFoldersIntent.Close) },
                )
            },
        )
        LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth()) {
            screen.reason?.let { reason ->
                item(key = "reason") {
                    NewAgentFoldersNote(text = reason.resolve())
                    OtButton(
                        label = stringResource(Res.string.new_agent_retry),
                        onClick = { onIntent(NewAgentFoldersIntent.Retry) },
                        modifier = Modifier.padding(horizontal = OtSpace.s16),
                    )
                }
            }
            if (folders == null && screen.isReading) {
                item(
                    key = "reading",
                ) { NewAgentFoldersNote(text = stringResource(Res.string.new_agent_folders_reading)) }
            }
            if (folders?.folders?.isEmpty() == true) {
                item(key = "empty") { NewAgentFoldersNote(text = stringResource(Res.string.new_agent_folders_empty)) }
            }
            items(items = folders?.folders.orEmpty(), key = { folder -> "f:" + folder.name }) { folder ->
                OtRow(
                    title = folder.name,
                    onClick = { onIntent(NewAgentFoldersIntent.Enter(name = folder.name)) },
                    lead = {
                        OtIcon(
                            icon = if (folder.isRepo) {
                                Lucide.FolderGit2
                            } else {
                                Lucide.Folder
                            },
                        )
                    },
                    modifier = Modifier.padding(horizontal = OtSpace.s8),
                )
            }
            if (folders?.isCut == true) {
                item(key = "cut") { NewAgentFoldersNote(text = stringResource(Res.string.new_agent_folders_cut)) }
            }
        }
        NewAgentFoldersEnd(state = state, onIntent = onIntent)
    }
}

@Composable
private fun NewAgentFoldersEnd(
    state: State<NewAgentFoldersState>,
    onIntent: (NewAgentFoldersIntent) -> Unit,
) {
    val screen = state.value
    val name = remember(state) { derivedStateOf { state.value.name } }
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = OtSpace.s16, vertical = OtSpace.s12),
        verticalArrangement = Arrangement.spacedBy(OtSpace.s12),
    ) {
        OtButton(
            label = stringResource(Res.string.new_agent_folder_use),
            onClick = { onIntent(NewAgentFoldersIntent.Choose) },
            modifier = Modifier.fillMaxWidth(),
            emphasis = OtEmphasis.Primary,
            enabled = screen.folders != null,
        )
        DsTextField(
            text = name,
            onChange = { text -> onIntent(NewAgentFoldersIntent.Name(text = text)) },
            placeholder = stringResource(Res.string.new_agent_project_name),
            action = {
                OtButton(
                    label = stringResource(Res.string.new_agent_project_create),
                    onClick = { onIntent(NewAgentFoldersIntent.Create) },
                    enabled = screen.canCreate,
                )
            },
        )
    }
}

@Composable
private fun NewAgentFoldersNote(text: String) {
    BasicText(
        text = text,
        modifier = Modifier.fillMaxWidth().padding(horizontal = OtSpace.s16, vertical = OtSpace.s12),
        style = OtTheme.type.body.copy(color = OtTheme.colors.content04),
    )
}

@DsPreview
@Composable
private fun Preview() {
    NewAgentFoldersContent(
        state = rememberUpdatedState(
            NewAgentFoldersState(
                macId = "m1",
                folders = AgentFolders(
                    path = "~/code",
                    parent = "~",
                    folders = listOf(
                        AgentFolder(name = "atlas", isRepo = true),
                        AgentFolder(name = "notes", isRepo = false),
                    ),
                    isCut = false,
                ),
            ),
        ),
        onIntent = {},
    )
}
