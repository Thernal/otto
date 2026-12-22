package io.thernal.otto.features.home.impl.presentation.view.projects.contract

import androidx.compose.runtime.Immutable
import io.thernal.otto.features.home.impl.presentation.view.projects.model.ProjectGroup

/** What leaves Projects: a group's page, the archive, and a new agent in a project. */
@Immutable
data class ProjectsCallbacks(
    val onGroup: (ProjectGroup) -> Unit,
    val onArchive: () -> Unit,
    val onOpen: () -> Unit,
)
