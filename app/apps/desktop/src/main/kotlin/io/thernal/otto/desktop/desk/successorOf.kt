package io.thernal.otto.desktop.desk

/**
 * The agent that took [cleared]'s place: a cleared session starts under a new id, in the same place under the same
 * name. [known] are the agents listed before it was cleared.
 */
internal fun DeskAgents.successorOf(
    cleared: DeskAgentItem,
    known: Set<DeskAgentRef>,
): DeskAgentItem? = all.singleOrNull { agent ->
    agent.ref !in known && agent.ref.macId == cleared.ref.macId && agent.path == cleared.path &&
        agent.branch == cleared.branch
}
