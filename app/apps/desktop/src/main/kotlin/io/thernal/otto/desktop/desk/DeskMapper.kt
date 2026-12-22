package io.thernal.otto.desktop.desk

import io.thernal.otto.core.designsystem.components.state.DsState
import io.thernal.otto.core.designsystem.foundation.format.age
import io.thernal.otto.core.protocol.AssistantDto
import io.thernal.otto.core.protocol.AssistantState
import io.thernal.otto.core.protocol.TaskState
import io.thernal.otto.desktop.board.BoardSource
import io.thernal.otto.desktop.board.BoardState
import io.thernal.otto.desktop.board.ownAssistant
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.datetime.TimeZone

/** The window's state at [now]: Otto, the Mac and what waits, from the board, and whether the daemon is there. */
fun BoardState.toDesk(
    now: Instant,
    timeZone: TimeZone,
): DeskState {
    val assistant = ownAssistant()
    val mac = assistant?.let { board.macs[it.macId] } ?: board.macs.values.firstOrNull()
    val seen = mac?.let { Instant.fromEpochMilliseconds(it.lastSeenAt) }
    val isOnline = isConnected && (seen == null || now - seen < OFFLINE_AFTER)
    val offlineSince = if (isConnected) seen else lostAt?.let(Instant::fromEpochMilliseconds)
    val offlineAge = offlineSince?.let { age(it, now, timeZone) }.orEmpty()
    val name = mac?.name ?: "Otto"
    return DeskState(
        needsCount = board.needsCount(now),
        mac = DeskMac(
            isOnline = isOnline,
            age = offlineAge,
            name = name,
            isRemote = source == BoardSource.Remote,
            description = if (source == BoardSource.Remote) {
                "$name — read over the internet: no Otto daemon runs on this computer"
            } else if (isOnline) {
                val sinceSeen = seen?.let { " seen ${age(it, now, timeZone)} ago" }.orEmpty()
                "$name — online,$sinceSeen".trimEnd(',')
            } else {
                "$name — offline for $offlineAge; what you see is from then"
            },
        ),
        otto = assistant.toDeskOtto(isOnline = isOnline, now = now, timeZone = timeZone),
        isOttoTyping = isOnline && assistant?.isTyping == true,
        waiting = board.tasks.filterValues { it.state == TaskState.Waiting }.keys,
        appVersion = System.getProperty(APP_VERSION_PROPERTY),
        devices = toDeskDevices(now),
        agents = toDeskAgents(now, timeZone),
        isStale = !isOnline,
    )
}

private fun AssistantDto?.toDeskOtto(
    isOnline: Boolean,
    now: Instant,
    timeZone: TimeZone,
): DeskOtto {
    val state = when {
        !isOnline -> DsState.Offline
        this == null -> DsState.Idle
        else -> when (this.state) {
            AssistantState.Working -> DsState.Working
            AssistantState.Waiting -> DsState.Needs
            AssistantState.Idle -> DsState.Idle
            AssistantState.Starting -> DsState.Queued
            AssistantState.Stopped -> DsState.Stopped
        }
    }
    return DeskOtto(
        state = state,
        description = "Otto: ${state.word()}",
        canStop = isOnline && this?.state == AssistantState.Working,
        line = this?.lastLine.orEmpty(),
        age = this?.let { age(Instant.fromEpochMilliseconds(it.updatedAt), now, timeZone) }.orEmpty(),
    )
}

/** A Mac writes itself every 5 minutes: one not seen for two of them is taken as off. */
internal val OFFLINE_AFTER = 11.minutes

/** The version jpackage gives a packaged app's JVM. */
private const val APP_VERSION_PROPERTY = "jpackage.app-version"
