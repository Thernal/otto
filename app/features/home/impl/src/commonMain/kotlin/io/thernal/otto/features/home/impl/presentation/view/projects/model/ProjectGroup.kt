package io.thernal.otto.features.home.impl.presentation.view.projects.model

import androidx.compose.runtime.Immutable
import io.thernal.otto.core.designsystem.components.ot.OtStateKind

/** A group's row: its folder on a computer, its name, the glyph of its agent that most needs the owner, that one's line. */
@Immutable
data class ProjectGroup(
    val macId: String,
    val path: String,
    val name: String,
    val state: OtStateKind,
    val line: String,
    val sessionId: String,
)
