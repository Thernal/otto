package io.thernal.otto.features.sessions.impl.data.mapper

import io.thernal.otto.core.protocol.HubRepoDto
import io.thernal.otto.features.sessions.api.domain.model.AgentHub

/** A repo whose `present` is left out is there. */
internal fun HubRepoDto.toAgentHub(): AgentHub {
    return AgentHub(
        hub = hub,
        name = name,
        path = path,
        remote = remote,
        isPresent = isPresent != false,
        account = account,
    )
}
