package io.thernal.otto.features.people.impl.data.mapper

import io.thernal.otto.core.protocol.RequestDto
import io.thernal.otto.core.protocol.RequestState
import io.thernal.otto.features.people.api.domain.model.PersonRequest
import io.thernal.otto.features.people.api.domain.model.PersonRequestState

internal fun RequestDto.toPersonRequest(id: String): PersonRequest {
    return PersonRequest(
        id = id,
        macId = macId,
        mac = mac,
        personId = personId,
        person = person,
        command = command,
        words = words,
        params = params,
        state = when (state) {
            RequestState.Asks -> PersonRequestState.Asks
            RequestState.Running -> PersonRequestState.Running
            RequestState.Done -> PersonRequestState.Done
            RequestState.Failed -> PersonRequestState.Failed
            RequestState.Refused -> PersonRequestState.Refused
        },
        isAlways = isAlways,
        path = path,
        sessionId = sessionId,
        error = error,
        createdAt = createdAt,
        updatedAt = updatedAt,
    )
}
