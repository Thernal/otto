package io.thernal.otto.features.sessions.impl.presentation.view.newagent.components

internal data class NewAgentInputState(
    val draft: String,
    val canStart: Boolean,
    val isStarting: Boolean,
)
