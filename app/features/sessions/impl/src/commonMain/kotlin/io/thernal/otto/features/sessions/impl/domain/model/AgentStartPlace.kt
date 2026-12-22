package io.thernal.otto.features.sessions.impl.domain.model

/** Where a new agent works: left to its computer ([Auto]), the repo's checkout, or a worktree of its own. */
enum class AgentStartPlace {
    Auto,
    Checkout,
    Worktree,
}
