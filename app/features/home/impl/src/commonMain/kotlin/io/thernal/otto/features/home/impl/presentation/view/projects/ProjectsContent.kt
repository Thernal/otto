package io.thernal.otto.features.home.impl.presentation.view.projects

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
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
import io.thernal.otto.features.home.impl.presentation.components.QuietLine
import io.thernal.otto.features.home.impl.presentation.view.projects.components.ProjectRow
import io.thernal.otto.features.home.impl.presentation.view.projects.components.ProjectsDeviceRow
import io.thernal.otto.features.home.impl.presentation.view.projects.contract.ProjectsCallbacks
import io.thernal.otto.features.home.impl.presentation.view.projects.contract.ProjectsIntent
import io.thernal.otto.features.home.impl.presentation.view.projects.contract.ProjectsState
import io.thernal.otto.features.home.impl.presentation.view.projects.model.ProjectItem
import io.thernal.otto.features.home.impl.presentation.view.projects.model.ProjectsDevice
import org.jetbrains.compose.resources.stringResource
import otto.features.home.impl.generated.resources.Res
import otto.features.home.impl.generated.resources.home_tab_projects
import otto.features.home.impl.generated.resources.projects_archive
import otto.features.home.impl.generated.resources.projects_empty
import otto.features.home.impl.generated.resources.projects_new_agent

/** The computers and their projects, the archive under them, a new agent at the bottom. */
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
            val screen = state.value
            screen.devices.forEach { device ->
                if (screen.isHeaded) {
                    item(key = "d:" + device.id) {
                        ProjectsDeviceRow(
                            device = device,
                            onToggle = { onIntent(ProjectsIntent.Toggle(macId = device.id)) },
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
                if (device.isOpen || !screen.isHeaded) {
                    projects(device = device, isHeaded = screen.isHeaded, onProject = callbacks.onProject)
                }
            }
            if (screen.isLoaded && screen.devices.isEmpty()) {
                item(key = "empty") { QuietLine(text = stringResource(Res.string.projects_empty)) }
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
                    label = stringResource(Res.string.projects_new_agent),
                    emphasis = OtEmphasis.Secondary,
                    onClick = callbacks.onNewAgent,
                ),
            ),
        )
    }
}

private fun LazyListScope.projects(
    device: ProjectsDevice,
    isHeaded: Boolean,
    onProject: (ProjectItem) -> Unit,
) {
    val inset = if (isHeaded) {
        OtSpace.s16
    } else {
        0.dp
    }
    if (device.projects.isEmpty()) {
        item(key = "e:" + device.id) {
            QuietLine(
                text = stringResource(Res.string.projects_empty),
                modifier = Modifier.animateItem().padding(start = inset),
            )
        }
    }
    items(items = device.projects, key = { project -> "p:" + project.macId + project.id }) { project ->
        ProjectRow(
            project = project,
            onClick = { onProject(project) },
            modifier = Modifier.animateItem().padding(start = inset),
        )
    }
}

@DsPreview
@Composable
private fun Preview() {
    ProjectsContent(
        state = rememberUpdatedState(ProjectsState(isLoaded = true)),
        onIntent = {},
        callbacks = ProjectsCallbacks(onProject = {}, onArchive = {}, onNewAgent = {}),
    )
}
