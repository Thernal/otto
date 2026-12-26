package io.thernal.otto.features.sessions.impl.data.mapper

import io.thernal.otto.core.protocol.AgentStatus
import io.thernal.otto.core.protocol.LimitDayDto
import io.thernal.otto.core.protocol.LimitWindowDto
import io.thernal.otto.core.protocol.LimitsDto
import io.thernal.otto.core.protocol.LiveSessionDto
import io.thernal.otto.core.protocol.LiveState
import io.thernal.otto.core.protocol.MacDto
import io.thernal.otto.core.protocol.ResourceSlotDto
import io.thernal.otto.core.protocol.ResourcesDto
import io.thernal.otto.core.protocol.shownStatus
import io.thernal.otto.features.sessions.api.domain.model.AccountLimits
import io.thernal.otto.features.sessions.api.domain.model.LimitDay
import io.thernal.otto.features.sessions.api.domain.model.LimitWindow
import io.thernal.otto.features.sessions.api.domain.model.LiveSession
import io.thernal.otto.features.sessions.api.domain.model.Mac
import io.thernal.otto.features.sessions.api.domain.model.MachineResources
import io.thernal.otto.features.sessions.api.domain.model.ResourceHolder
import io.thernal.otto.features.sessions.api.domain.model.ResourceSlot
import io.thernal.otto.features.sessions.api.domain.model.SessionState

internal fun LiveSessionDto.toLiveSession(
    macId: String,
    id: String,
): LiveSession {
    return LiveSession(
        macId = macId,
        id = id,
        accountId = accountId,
        alias = alias,
        project = project,
        cwd = cwd,
        state = toSessionState(),
        title = title,
        lastLine = lastLine,
        model = model,
        context = context,
        isInTmux = isInTmux == true,
        updatedAt = updatedAt,
        name = tab?.name ?: name,
        repo = repo?.toAgentRepo(),
        branch = branch,
        worktree = worktree,
        parentId = parent,
        origin = origin?.toAgentOrigin(),
        since = since,
        point = point?.toAgentPoint(),
        load = load?.toAgentLoad(),
        about = about,
        isInBackground = isInBackground == true && shownStatus() == AgentStatus.Pending,
        isAtPrompt = state in setOf(LiveState.Working, LiveState.Idle, LiveState.Done),
        finishedAt = finishedAt,
    )
}

/** What needs the owner by what it asks for; else its status. */
private fun LiveSessionDto.toSessionState(): SessionState {
    return when (state) {
        LiveState.Waiting, LiveState.Asks, LiveState.Permission, LiveState.Stuck, LiveState.Failed ->
            state.toSessionState()

        LiveState.Working, LiveState.Idle, LiveState.Done -> when (shownStatus()) {
            AgentStatus.Idle -> SessionState.Idle
            AgentStatus.Working -> SessionState.Working
            AgentStatus.Waiting -> SessionState.Asks
            AgentStatus.Pending -> SessionState.Pending
            AgentStatus.Done -> SessionState.Done
        }
    }
}

internal fun MacDto.toMac(id: String): Mac {
    return Mac(id = id, name = name, aliases = aliases, lastSeenAt = lastSeenAt, testPhone = testPhone)
}

internal fun LimitsDto.toAccountLimits(accountId: String): AccountLimits {
    return AccountLimits(
        accountId = accountId,
        fiveHour = fiveHour?.toLimitWindow(),
        sevenDay = sevenDay?.toLimitWindow(),
        day = day?.toLimitDay(),
        updatedAt = updatedAt,
    )
}

private fun LimitDayDto.toLimitDay(): LimitDay {
    return LimitDay(startedAt = startedAt, weekUsed = weekUsed)
}

private fun LimitWindowDto.toLimitWindow(): LimitWindow {
    return LimitWindow(usedPercentage = usedPercentage, resetsAt = resetsAt)
}

/** A slot the node leaves out is free: no holder, nobody waiting. */
internal fun ResourcesDto.toMachineResources(macId: String): MachineResources {
    return MachineResources(
        macId = macId,
        android = android.toResourceSlot(),
        ios = ios.toResourceSlot(),
        build = build.toResourceSlot(),
        updatedAt = updatedAt,
    )
}

internal fun ResourceSlotDto?.toResourceSlot(): ResourceSlot {
    return ResourceSlot(
        holder = this?.holder?.let { holder -> ResourceHolder(taskId = holder.taskId, label = holder.label) },
        since = this?.since,
        waiting = this?.waiting ?: 0,
    )
}
