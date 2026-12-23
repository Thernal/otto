package io.thernal.otto.features.sessions.impl.data.mapper

import io.thernal.otto.features.sessions.impl.domain.model.AgentStart
import io.thernal.otto.features.sessions.impl.domain.model.AgentStartModel
import io.thernal.otto.features.sessions.impl.domain.model.AgentStartPermissionMode
import io.thernal.otto.features.sessions.impl.domain.model.AgentStartPlace

/** `agentStart`'s args: only what was chosen, beside the repo and the model the chat shows. */
internal fun AgentStart.toArgs(): Map<String, String> {
    return buildMap {
        if (repo != null) {
            put("repo", repo)
        } else if (path != null) {
            put("path", path)
            if (isNew) {
                put("create", "true")
            }
        }
        put("model", model.toArg())
        permissionMode.toArg()?.let { mode -> put("permissionMode", mode) }
        when (place) {
            AgentStartPlace.Auto -> Unit
            AgentStartPlace.Checkout -> put("where", "checkout")
            AgentStartPlace.Worktree -> put("where", "worktree")
        }
        val named = branch.trim()
        if (place != AgentStartPlace.Checkout && named.isNotEmpty()) {
            put("branch", named)
        }
        account?.let { alias -> put("account", alias) }
        val first = message.trim()
        if (first.isNotEmpty()) {
            put("message", first)
        }
    }
}

private fun AgentStartModel.toArg(): String {
    return when (this) {
        AgentStartModel.Opus -> "opus"
        AgentStartModel.Sonnet -> "sonnet"
        AgentStartModel.Haiku -> "haiku"
    }
}

/** `null` is not sent: any word for the computer's default fails there. */
private fun AgentStartPermissionMode.toArg(): String? {
    return when (this) {
        AgentStartPermissionMode.Default -> null
        AgentStartPermissionMode.Manual -> "manual"
        AgentStartPermissionMode.AcceptEdits -> "acceptEdits"
        AgentStartPermissionMode.Plan -> "plan"
        AgentStartPermissionMode.Auto -> "auto"
        AgentStartPermissionMode.DontAsk -> "dontAsk"
        AgentStartPermissionMode.BypassPermissions -> "bypassPermissions"
    }
}
