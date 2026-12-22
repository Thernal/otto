package io.thernal.otto.features.sessions.api.presentation.navigation

import androidx.compose.runtime.Immutable
import io.thernal.otto.core.navigation.api.presentation.model.Route

/**
 * A new agent's chat, opening on the computer [macId] and in the folder [path] when they are named. A closed agent
 * reopened names the [branch] it worked on, to go on there in a worktree, and its [model].
 */
@Immutable
data class NewAgentSharedRoute(
    val macId: String? = null,
    val path: String? = null,
    val branch: String? = null,
    val model: String? = null,
) : Route
