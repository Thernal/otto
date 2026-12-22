package io.thernal.otto.features.sessions.impl.presentation.view.closed.model

import androidx.compose.runtime.Immutable
import io.thernal.otto.core.designsystem.components.state.DsState

/**
 * What is known of the closed agent without its chat: its [name], when it closed ([closed]: day and time), and what
 * came of it — [result], [checked] how it was verified, and [work]: its branch and how long it took.
 */
@Immutable
data class ClosedChatHead(
    val name: String,
    val state: DsState,
    val closed: String,
    val model: String?,
    val repo: String?,
    val result: String?,
    val checked: String?,
    val work: String,
)
