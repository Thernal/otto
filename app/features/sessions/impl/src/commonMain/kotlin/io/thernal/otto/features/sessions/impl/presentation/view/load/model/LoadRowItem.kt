package io.thernal.otto.features.sessions.impl.presentation.view.load.model

import io.thernal.otto.core.designsystem.components.state.DsState

/** An agent holding load: [word] says why, [isReported] when the agent said it and Otto did not estimate it. */
data class LoadRowItem(
    val key: String,
    val state: DsState,
    val name: String,
    val repo: String,
    val word: String,
    val points: Int,
    val isReported: Boolean,
)
