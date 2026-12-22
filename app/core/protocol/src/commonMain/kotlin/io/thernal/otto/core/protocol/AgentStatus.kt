package io.thernal.otto.core.protocol

import kotlinx.serialization.Serializable

/** An agent's status, set by the agent itself or by the hooks; one this version does not know reads as [Idle]. */
@Serializable(with = AgentStatusSerializer::class)
enum class AgentStatus(val wire: String) {
    /** Just opened, or stopped by the owner: it waits for a message. */
    Idle("idle"),

    Working("working"),

    /** It needs the owner: a question, an approval, a choice, a failure. */
    Waiting("waiting"),

    /** It waits on something long that is not the owner: a build, a CI run, a release. */
    Pending("pending"),

    Done("done"),
}

/** The session's status; from a daemon that writes none, what its state says. */
fun LiveSessionDto.shownStatus(): AgentStatus {
    return status ?: when (state) {
        LiveState.Working -> AgentStatus.Working

        LiveState.Waiting, LiveState.Asks, LiveState.Permission, LiveState.Stuck, LiveState.Failed ->
            AgentStatus.Waiting

        LiveState.Done -> AgentStatus.Done

        LiveState.Idle -> when {
            isInBackground == true -> AgentStatus.Pending
            finishedAt != null -> AgentStatus.Done
            else -> AgentStatus.Idle
        }
    }
}
