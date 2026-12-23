package io.thernal.otto.features.home.impl.presentation.view.projects.contract

import androidx.compose.runtime.Immutable
import io.thernal.otto.features.home.impl.presentation.view.projects.model.ProjectsDevice
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/** The owner's computers and their projects; with one alone its projects stand by themselves ([isHeaded] is false). */
@Immutable
data class ProjectsState(
    val isLoaded: Boolean = false,
    val devices: ImmutableList<ProjectsDevice> = persistentListOf(),
) {
    val isHeaded: Boolean get() = devices.size > 1
}
