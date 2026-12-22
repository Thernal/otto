package io.thernal.otto.core.designsystem.components.subagents

/** How an agent's subagents stand: [Running] some work, [Waiting] one needs the owner, [Done] none works. */
enum class DsSubagentsStatus { Running, Waiting, Done }
