package io.thernal.otto.features.sessions.impl.data.mapper

import io.thernal.otto.core.protocol.LoadDto
import io.thernal.otto.core.protocol.MemoryDto
import io.thernal.otto.core.protocol.QueuedStartDto
import io.thernal.otto.features.sessions.api.domain.model.Account
import io.thernal.otto.features.sessions.api.domain.model.LoadHolder
import io.thernal.otto.features.sessions.api.domain.model.MachineDisk
import io.thernal.otto.features.sessions.api.domain.model.MachineLoad
import io.thernal.otto.features.sessions.api.domain.model.MachineMemory
import io.thernal.otto.features.sessions.api.domain.model.MemoryPressure
import io.thernal.otto.features.sessions.api.domain.model.QueueWait
import io.thernal.otto.features.sessions.api.domain.model.QueuedStart

internal fun LoadDto.toMachineLoad(macId: String): MachineLoad {
    return MachineLoad(
        macId = macId,
        budget = budget,
        used = used,
        holders = holders.map { holder -> LoadHolder(sessionId = holder.sessionId, points = holder.points) },
        queue = queue.map { start -> start.toQueuedStart() },
        memory = memory?.toMachineMemory(),
        buildSlot = slot.toResourceSlot(),
        updatedAt = updatedAt,
        disk = disk?.let { held -> MachineDisk(usedGb = held.usedGb, totalGb = held.totalGb) },
        cpuPct = cpu,
    )
}

private fun QueuedStartDto.toQueuedStart(): QueuedStart {
    return QueuedStart(
        name = name,
        model = model,
        repo = repo,
        parentName = parentName,
        wait = when (wait) {
            "budget" -> QueueWait.Budget
            "account" -> QueueWait.Account
            "memory" -> QueueWait.Memory
            else -> null
        },
        startsAt = at,
    )
}

private fun MemoryDto.toMachineMemory(): MachineMemory {
    return MachineMemory(
        usedGb = usedGb,
        totalGb = totalGb,
        freePct = freePct,
        pressure = when (pressure) {
            "normal" -> MemoryPressure.Normal
            "warn" -> MemoryPressure.Warn
            "critical" -> MemoryPressure.Critical
            else -> null
        },
        swapGb = swapGb,
    )
}
