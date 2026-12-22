package io.thernal.otto.features.home.impl.presentation.view.projects.model

import androidx.compose.runtime.Immutable
import io.thernal.otto.core.designsystem.components.ot.OtStateKind
import kotlinx.collections.immutable.ImmutableList

/** A project: its groups when open; folded, the glyph of what most needs the owner in it. */
@Immutable
data class ProjectItem(
    val name: String,
    val isOpen: Boolean,
    val top: OtStateKind?,
    val groups: ImmutableList<ProjectGroup>,
)
