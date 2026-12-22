package io.thernal.otto.features.sessions.impl.data.mapper

import io.thernal.otto.core.protocol.EventDto
import io.thernal.otto.features.sessions.api.domain.model.MachineEvent

/** `null` for a kind other than `ready`: a reader ignores it. */
internal fun EventDto.toMachineEvent(macId: String): MachineEvent? {
    if (kind != "ready") {
        return null
    }
    return MachineEvent(macId = macId, text = text, route = route, at = at)
}
