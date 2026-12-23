package io.thernal.otto.features.home.impl.presentation.view.numbers.mapper

import io.thernal.otto.features.home.impl.presentation.view.numbers.model.NumbersMeter
import io.thernal.otto.features.home.impl.presentation.view.numbers.model.NumbersMeterName
import io.thernal.otto.features.sessions.api.domain.model.Mac
import io.thernal.otto.features.sessions.api.domain.model.MachineDisk
import io.thernal.otto.features.sessions.api.domain.model.MachineLoad
import io.thernal.otto.features.sessions.api.domain.model.MachineMemory
import io.thernal.otto.features.sessions.api.domain.model.MemoryPressure
import io.thernal.otto.features.sessions.api.domain.model.ResourceSlot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant
import kotlinx.datetime.TimeZone

class NumbersStateMappersTest {
    private val load = MachineLoad(
        macId = "mac",
        budget = 8,
        used = 4,
        holders = emptyList(),
        queue = emptyList(),
        memory = MachineMemory(
            usedGb = 8.0,
            totalGb = 16.0,
            freePct = 50,
            pressure = MemoryPressure.Normal,
            swapGb = 0.0,
        ),
        buildSlot = ResourceSlot(holder = null, since = null, waiting = 0),
        updatedAt = NOW,
        disk = MachineDisk(usedGb = 428.1, totalGb = 494.3),
        cpuPct = 41,
    )

    @Test
    fun `a computer shows its processors, memory, storage and agents`() {
        assertEquals(
            listOf(
                NumbersMeter(name = NumbersMeterName.Cpu, percent = 41, amount = "41%"),
                NumbersMeter(name = NumbersMeterName.Memory, percent = 50, amount = "8.0", whole = "16 GB"),
                NumbersMeter(name = NumbersMeterName.Storage, percent = 86, amount = "428", whole = "494 GB"),
                NumbersMeter(name = NumbersMeterName.Agents, percent = 50, amount = "4", whole = "8"),
            ),
            metersOf(load),
        )
    }

    @Test
    fun `what an older daemon does not send is left out`() {
        assertEquals(
            listOf(NumbersMeterName.Memory, NumbersMeterName.Agents),
            metersOf(load.copy(disk = null, cpuPct = null)).map { meter -> meter.name },
        )
    }

    private fun metersOf(load: MachineLoad): List<NumbersMeter> {
        val state = toNumbersState(
            macs = listOf(Mac(id = "mac", name = "Home", aliases = emptyMap(), lastSeenAt = NOW)),
            loads = listOf(load),
            resources = emptyList(),
            accounts = emptyList(),
            limits = emptyList(),
            now = Instant.fromEpochMilliseconds(NOW),
            zone = TimeZone.UTC,
        )
        return state.computers.single().meters
    }

    private companion object {
        const val NOW = 1_793_000_000_000
    }
}
