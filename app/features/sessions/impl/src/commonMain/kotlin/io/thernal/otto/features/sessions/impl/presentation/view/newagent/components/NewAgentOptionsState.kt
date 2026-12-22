package io.thernal.otto.features.sessions.impl.presentation.view.newagent.components

import io.thernal.otto.features.sessions.impl.domain.model.AgentStartModel
import io.thernal.otto.features.sessions.impl.domain.model.AgentStartPermissionMode
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.model.NewAgentOption
import kotlinx.collections.immutable.ImmutableList

/**
 * The options as they stand: [computer] is `null` with one computer only, [account] while the computer's default
 * one is taken. [slash] are the "/" menu's, shown instead of an open picker.
 */
internal data class NewAgentOptionsState(
    val computer: String?,
    val folder: String?,
    val model: AgentStartModel,
    val permissionMode: AgentStartPermissionMode,
    val branch: String,
    val isInWorktree: Boolean,
    val account: String?,
    val slash: ImmutableList<NewAgentOption>,
)
