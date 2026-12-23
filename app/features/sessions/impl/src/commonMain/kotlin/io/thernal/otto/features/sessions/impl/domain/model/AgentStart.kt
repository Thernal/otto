package io.thernal.otto.features.sessions.impl.domain.model

/**
 * What a new agent is opened with: a hub's [repo] by name, or else the folder at [path]. A [branch] goes with a
 * worktree; a blank [message], a `null` [account] and the default [permissionMode] are left to the computer.
 * With [isNew] the folder at [path] is made first: a new project.
 */
data class AgentStart(
    val repo: String?,
    val path: String?,
    val model: AgentStartModel,
    val permissionMode: AgentStartPermissionMode,
    val place: AgentStartPlace,
    val branch: String,
    val account: String?,
    val message: String,
    val isNew: Boolean = false,
)
