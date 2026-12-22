package io.thernal.otto.features.sessions.impl.presentation.view.load.mapper

import io.thernal.otto.core.designsystem.foundation.format.clock
import io.thernal.otto.features.sessions.api.domain.model.Mac
import io.thernal.otto.features.sessions.api.domain.model.MachineLoad
import io.thernal.otto.features.sessions.api.domain.model.ResourceSlot
import io.thernal.otto.features.sessions.impl.presentation.view.load.model.LoadMemory
import kotlin.math.roundToInt
import kotlin.time.Instant
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.datetime.TimeZone

internal fun List<MachineLoad>.toMemories(
    computers: Map<String, Mac>,
    timeZone: TimeZone,
): ImmutableList<LoadMemory> {
    val reporting = filter { load -> load.memory != null }
    return reporting.mapNotNull { load ->
        val memory = load.memory ?: return@mapNotNull null
        LoadMemory(
            macId = load.macId,
            computer = computers[load.macId]?.name.takeIf { reporting.size > 1 },
            usedGb = memory.usedGb.toGigabytes(),
            totalGb = memory.totalGb.toGigabytes(),
            percent = if (memory.totalGb > 0) {
                (memory.usedGb / memory.totalGb * FULL).roundToInt()
            } else {
                0
            },
            slot = load.buildSlot.toSlotLine(timeZone = timeZone),
        )
    }
        .toImmutableList()
}

/** One decimal at most: `21.4`, `32`. */
private fun Double.toGigabytes(): String {
    return ((this * TENTHS).roundToInt() / TENTHS).toString().removeSuffix(".0")
}

private fun ResourceSlot.toSlotLine(timeZone: TimeZone): String? {
    val label = holder?.label ?: return null
    val taken = since?.let { clock(at = Instant.fromEpochMilliseconds(it), timeZone = timeZone) }
    return listOfNotNull(label, taken).joinToString(" · ")
}

private const val FULL = 100
private const val TENTHS = 10.0
