package io.thernal.otto.features.sessions.impl.presentation.view.group.model

import androidx.compose.runtime.Immutable
import io.thernal.otto.core.designsystem.components.ot.OtStateKind

/** An agent's tab in its group: its name and its state's glyph. */
@Immutable
data class GroupTab(
    val sessionId: String,
    val title: String,
    val state: OtStateKind,
)
