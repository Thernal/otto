package io.thernal.otto.features.sessions.impl.presentation.view.newagent.mapper

import otto.features.sessions.impl.generated.resources.Res
import otto.features.sessions.impl.generated.resources.new_agent_permission_accept_edits
import otto.features.sessions.impl.generated.resources.new_agent_permission_accept_edits_text
import otto.features.sessions.impl.generated.resources.new_agent_permission_auto
import otto.features.sessions.impl.generated.resources.new_agent_permission_auto_text
import otto.features.sessions.impl.generated.resources.new_agent_permission_bypass
import otto.features.sessions.impl.generated.resources.new_agent_permission_bypass_text
import otto.features.sessions.impl.generated.resources.new_agent_permission_default
import otto.features.sessions.impl.generated.resources.new_agent_permission_default_text
import otto.features.sessions.impl.generated.resources.new_agent_permission_dont_ask
import otto.features.sessions.impl.generated.resources.new_agent_permission_dont_ask_text
import otto.features.sessions.impl.generated.resources.new_agent_permission_manual
import otto.features.sessions.impl.generated.resources.new_agent_permission_manual_text
import otto.features.sessions.impl.generated.resources.new_agent_permission_plan
import otto.features.sessions.impl.generated.resources.new_agent_permission_plan_text
import io.thernal.otto.features.sessions.impl.domain.model.AgentStartPermissionMode
import org.jetbrains.compose.resources.StringResource

internal fun AgentStartPermissionMode.toTitle(): StringResource {
    return when (this) {
        AgentStartPermissionMode.Default -> Res.string.new_agent_permission_default
        AgentStartPermissionMode.Manual -> Res.string.new_agent_permission_manual
        AgentStartPermissionMode.AcceptEdits -> Res.string.new_agent_permission_accept_edits
        AgentStartPermissionMode.Plan -> Res.string.new_agent_permission_plan
        AgentStartPermissionMode.Auto -> Res.string.new_agent_permission_auto
        AgentStartPermissionMode.DontAsk -> Res.string.new_agent_permission_dont_ask
        AgentStartPermissionMode.BypassPermissions -> Res.string.new_agent_permission_bypass
    }
}

/** What the mode means, under its title among the choices. */
internal fun AgentStartPermissionMode.toDetail(): StringResource {
    return when (this) {
        AgentStartPermissionMode.Default -> Res.string.new_agent_permission_default_text
        AgentStartPermissionMode.Manual -> Res.string.new_agent_permission_manual_text
        AgentStartPermissionMode.AcceptEdits -> Res.string.new_agent_permission_accept_edits_text
        AgentStartPermissionMode.Plan -> Res.string.new_agent_permission_plan_text
        AgentStartPermissionMode.Auto -> Res.string.new_agent_permission_auto_text
        AgentStartPermissionMode.DontAsk -> Res.string.new_agent_permission_dont_ask_text
        AgentStartPermissionMode.BypassPermissions -> Res.string.new_agent_permission_bypass_text
    }
}
