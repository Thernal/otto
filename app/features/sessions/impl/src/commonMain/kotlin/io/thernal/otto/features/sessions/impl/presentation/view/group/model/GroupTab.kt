package io.thernal.otto.features.sessions.impl.presentation.view.group.model

import androidx.compose.runtime.Immutable
import io.thernal.otto.core.designsystem.components.ot.OtStateKind

/** An agent's tab in its group: its name, its state's glyph, and whether a menu there would take what is typed. */
@Immutable
data class GroupTab(
    val sessionId: String,
    val title: String,
    val state: OtStateKind,
    val isAtMenu: Boolean = false,
)
