package io.thernal.otto.features.sessions.impl.data.mapper

import io.thernal.otto.core.protocol.ResourceHolderDto
import io.thernal.otto.core.protocol.ResourceSlotDto
import io.thernal.otto.core.protocol.ResourcesDto
import io.thernal.otto.features.sessions.api.domain.model.ResourceHolder
import io.thernal.otto.features.sessions.api.domain.model.ResourceSlot
import kotlin.test.Test
import kotlin.test.assertEquals

class SessionDtoMapperTest {
    @Test
    fun `a slot the node leaves out is free`() {
        val resources = ResourcesDto(updatedAt = 5).toMachineResources(macId = MAC_ID)

        val free = ResourceSlot(holder = null, since = null, waiting = 0)
        assertEquals(free, resources.android)
        assertEquals(free, resources.ios)
        assertEquals(free, resources.build)
        assertEquals(MAC_ID, resources.macId)
        assertEquals(5, resources.updatedAt)
    }

    @Test
    fun `a held slot keeps its holder and an absent waiting is none`() {
        val held = ResourceSlotDto(holder = ResourceHolderDto(taskId = "-t1", label = "Shopfront"), since = 7)

        val resources = ResourcesDto(android = held, updatedAt = 9).toMachineResources(macId = MAC_ID)

        assertEquals(
            ResourceSlot(holder = ResourceHolder(taskId = "-t1", label = "Shopfront"), since = 7, waiting = 0),
            resources.android,
        )
    }

    @Test
    fun `a slot only waited for is free with its waiters`() {
        val resources = ResourcesDto(build = ResourceSlotDto(waiting = 2), updatedAt = 9)
            .toMachineResources(macId = MAC_ID)

        assertEquals(ResourceSlot(holder = null, since = null, waiting = 2), resources.build)
    }
}

private const val MAC_ID = "q7ZpX2mN4vB8kT1w"
