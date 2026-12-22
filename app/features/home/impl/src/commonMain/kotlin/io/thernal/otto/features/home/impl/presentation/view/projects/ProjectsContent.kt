package io.thernal.otto.features.home.impl.presentation.view.projects

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import otto.features.home.impl.generated.resources.Res
import otto.features.home.impl.generated.resources.home_tab_projects
import otto.features.home.impl.generated.resources.projects_archive
import otto.features.home.impl.generated.resources.projects_empty
import otto.features.home.impl.generated.resources.projects_open
import io.thernal.otto.core.designsystem.components.ot.OtAction
import io.thernal.otto.core.designsystem.components.ot.OtActionBar
import io.thernal.otto.core.designsystem.components.ot.OtAppBar
import io.thernal.otto.core.designsystem.components.ot.OtChevron
import io.thernal.otto.core.designsystem.components.ot.OtEmphasis
import io.thernal.otto.core.designsystem.components.ot.OtRow
import io.thernal.otto.core.designsystem.components.ot.otTopRule
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.features.home.impl.presentation.view.projects.components.ProjectGroupRow
import io.thernal.otto.features.home.impl.presentation.view.projects.components.ProjectRow
import io.thernal.otto.features.home.impl.presentation.components.QuietLine
import io.thernal.otto.features.home.impl.presentation.view.projects.contract.ProjectsCallbacks
import io.thernal.otto.features.home.impl.presentation.view.projects.contract.ProjectsIntent
import io.thernal.otto.features.home.impl.presentation.view.projects.contract.ProjectsState
import org.jetbrains.compose.resources.stringResource

/** The projects and their groups, the archive under them, Open a project at the bottom. */
@Composable
internal fun ProjectsContent(
    state: State<ProjectsState>,
    onIntent: (ProjectsIntent) -> Unit,
    callbacks: ProjectsCallbacks,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize().background(OtTheme.colors.background02)) {
        OtAppBar(title = stringResource(Res.string.home_tab_projects))
        LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val projects = state.value.projects
            if (state.value.isLoaded && projects.isEmpty()) {
                item(key = "empty") { QuietLine(text = stringResource(Res.string.projects_empty)) }
            }
            projects.forEach { project ->
                item(key = "p:" + project.name) {
                    ProjectRow(project = project, onToggle = { onIntent(ProjectsIntent.Toggle(name = project.name)) })
                }
                if (project.isOpen) {
                    items(items = project.groups, key = { group -> "g:" + group.macId + group.path }) { group ->
                        ProjectGroupRow(group = group, onClick = { callbacks.onGroup(group) })
                    }
                }
            }
            item(key = "archive") {
                OtRow(
                    title = stringResource(Res.string.projects_archive),
                    onClick = callbacks.onArchive,
                    lead = { OtChevron(isOpen = false) },
                    isMedium = true,
                    modifier = Modifier
                        .padding(top = OtSpace.s8)
                        .otTopRule(OtTheme.colors.border01)
                        .padding(horizontal = OtSpace.s4, vertical = OtSpace.s4),
                )
            }
        }
        OtActionBar(
            actions = listOf(
                OtAction(
                    label = stringResource(Res.string.projects_open),
                    emphasis = OtEmphasis.Secondary,
                    onClick = callbacks.onOpen,
                ),
            ),
        )
    }
}

@DsPreview
@Composable
private fun Preview() {
    ProjectsContent(
        state = rememberUpdatedState(ProjectsState(isLoaded = true)),
        onIntent = {},
        callbacks = ProjectsCallbacks(onGroup = {}, onArchive = {}, onOpen = {}),
    )
}
