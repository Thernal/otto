package io.thernal.otto.features.home.impl.presentation.view.projects.contract

import androidx.compose.runtime.Immutable
import io.thernal.otto.features.home.impl.presentation.view.projects.model.ProjectItem

/** What leaves Projects: a project's page, the archive, and a new agent. */
@Immutable
data class ProjectsCallbacks(
    val onProject: (ProjectItem) -> Unit,
    val onArchive: () -> Unit,
    val onNewAgent: () -> Unit,
)
