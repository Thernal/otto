package io.thernal.otto.features.home.impl.presentation.view.projects.contract

import androidx.compose.runtime.Immutable
import io.thernal.otto.features.home.impl.presentation.view.projects.model.ProjectItem
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

@Immutable
data class ProjectsState(
    val isLoaded: Boolean = false,
    val projects: ImmutableList<ProjectItem> = persistentListOf(),
)
