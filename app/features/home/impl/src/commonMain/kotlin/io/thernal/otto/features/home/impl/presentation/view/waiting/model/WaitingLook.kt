package io.thernal.otto.features.home.impl.presentation.view.waiting.model

import androidx.compose.runtime.Immutable
import io.thernal.otto.features.home.impl.presentation.model.Ago

/** A finished agent that waits for a look, until the owner says done. */
@Immutable
data class WaitingLook(
    val key: String,
    val macId: String,
    val sessionId: String,
    val path: String,
    val title: String,
    val line: String,
    val ago: Ago,
    val finishedAt: Long,
)
