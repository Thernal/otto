package io.thernal.otto.features.home.impl.presentation.view.projects.model

import androidx.compose.runtime.Immutable
import io.thernal.otto.core.designsystem.components.ot.OtStateKind
import kotlinx.collections.immutable.ImmutableList

/** A computer over its projects, shown when it is open; folded, the glyph of what most needs the owner on it. */
@Immutable
data class ProjectsDevice(
    val id: String,
    val name: String,
    val isOnline: Boolean,
    val isOpen: Boolean,
    val top: OtStateKind?,
    val projects: ImmutableList<ProjectItem>,
)
