package io.thernal.otto.features.home.impl.presentation.view.projects.model

import androidx.compose.runtime.Immutable
import io.thernal.otto.core.designsystem.components.ot.OtStateKind

/**
 * A project on the computer [macId], its [id] there: how many terminals it has, and what of the agent that most needs
 * the owner: its glyph and line.
 */
@Immutable
data class ProjectItem(
    val macId: String,
    val id: String,
    val name: String,
    val top: OtStateKind,
    val line: String,
    val terminals: Int,
)
