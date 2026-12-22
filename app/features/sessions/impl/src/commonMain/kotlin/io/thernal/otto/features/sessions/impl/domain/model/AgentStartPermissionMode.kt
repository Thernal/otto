package io.thernal.otto.features.sessions.impl.domain.model

/**
 * What a new agent may do without asking, as Claude Code's `--permission-mode` has it; [Default] leaves it to the
 * computer.
 */
enum class AgentStartPermissionMode {
    Default,
    Manual,
    AcceptEdits,
    Plan,
    Auto,
    DontAsk,
    BypassPermissions,
}
