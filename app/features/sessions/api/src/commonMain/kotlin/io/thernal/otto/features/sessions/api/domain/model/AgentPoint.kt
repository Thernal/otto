package io.thernal.otto.features.sessions.api.domain.model

/** Where an agent waits and what can be picked there; [command] is a permission's, [excerpt] a screen's menu or a
 * failure's lines, [escKeys] what Esc sends to a screen. */
data class AgentPoint(
    val kind: AgentPointKind,
    val askId: String?,
    val command: String?,
    val excerpt: String?,
    val choices: List<AgentChoice>,
    val escKeys: List<String>,
)
