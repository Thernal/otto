package io.thernal.otto.features.otto.impl.data.mapper

import io.thernal.otto.core.protocol.LiveState
import io.thernal.otto.core.protocol.ProtocolJson
import io.thernal.otto.core.protocol.TaskDto
import io.thernal.otto.core.protocol.TaskState
import io.thernal.otto.core.protocol.TaskWorkerDto
import io.thernal.otto.features.otto.impl.data.model.NO_HUE
import io.thernal.otto.features.otto.impl.data.model.OttoTaskEntity
import io.thernal.otto.features.otto.impl.domain.model.OttoTask
import io.thernal.otto.features.otto.impl.domain.model.OttoTaskState
import io.thernal.otto.features.otto.impl.domain.model.OttoWorker
import io.thernal.otto.features.otto.impl.domain.model.OttoWorkerState
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer

/** [hue] is the phone's own, kept from the stored row ([placeHues]). */
internal fun TaskDto.toOttoTaskEntity(
    id: String,
    hue: Int = NO_HUE,
): OttoTaskEntity {
    return OttoTaskEntity(
        id = id,
        title = title,
        project = project,
        state = state,
        summary = summary,
        waitingOn = waitingOn,
        workers = ProtocolJson.encodeToString(serializer = Workers, value = workers),
        workbench = workbench,
        profile = toWireProfile(),
        createdAt = createdAt,
        updatedAt = updatedAt,
        hue = hue,
    )
}

internal fun OttoTaskEntity.toOttoTask(): OttoTask {
    return OttoTask(
        id = id,
        title = title,
        project = project,
        state = when (state) {
            TaskState.Queued -> OttoTaskState.Queued
            TaskState.Running -> OttoTaskState.Running
            TaskState.Waiting -> OttoTaskState.Waiting
            TaskState.Done -> OttoTaskState.Done
            TaskState.Failed -> OttoTaskState.Failed
        },
        summary = summary,
        waitingOn = waitingOn,
        workers = decodeWorkers(workers).map { (sessionId, worker) -> worker.toOttoWorker(sessionId = sessionId) },
        workbench = workbench,
        profile = profile.toOttoProfile(),
        createdAt = createdAt,
        updatedAt = updatedAt,
        hue = hue.coerceAtLeast(minimumValue = 0),
    )
}

/**
 * Gives a hue to each task that has none, in the order the tasks were made: the lowest place no open task holds —
 * so the tasks running together wear the palette's first, most distinct colours — and the lowest place of all when
 * every one is held. A task keeps its hue for good, done or not; only an open one holds its place.
 */
internal fun List<OttoTaskEntity>.placeHues(): List<OttoTaskEntity> {
    val held = filter { task -> task.hue != NO_HUE && task.state.isOpen() }.map { task -> task.hue }.toMutableList()
    val placed = sortedWith(compareBy({ task -> task.createdAt }, { task -> task.id })).associate { task ->
        if (task.hue != NO_HUE) {
            return@associate task.id to task.hue
        }
        val hue = generateSequence(0) { place -> place + 1 }.first { place -> place !in held }
        if (task.state.isOpen()) {
            held += hue
        }
        task.id to hue
    }
    return map { task -> task.copy(hue = placed.getValue(task.id)) }
}

private fun TaskState.isOpen(): Boolean {
    return this != TaskState.Done && this != TaskState.Failed
}

private fun TaskWorkerDto.toOttoWorker(sessionId: String): OttoWorker {
    return OttoWorker(
        sessionId = sessionId,
        macId = macId,
        alias = alias,
        project = project,
        state = when (state) {
            LiveState.Working -> OttoWorkerState.Working
            LiveState.Waiting, LiveState.Asks, LiveState.Permission, LiveState.Stuck -> OttoWorkerState.Waiting
            LiveState.Idle, LiveState.Done -> OttoWorkerState.Idle
            LiveState.Failed -> OttoWorkerState.Failed
        },
        lastLine = lastLine,
        isTyping = isTyping,
    )
}

private fun decodeWorkers(json: String): Map<String, TaskWorkerDto> {
    return try {
        ProtocolJson.decodeFromString(deserializer = Workers, string = json)
    } catch (
        // Stored by an older version: the task shows without its workers until `/tasks` brings them again.
        @Suppress("SwallowedException") unreadable: SerializationException,
    ) {
        emptyMap()
    }
}

private val Workers = MapSerializer(keySerializer = String.serializer(), valueSerializer = TaskWorkerDto.serializer())
