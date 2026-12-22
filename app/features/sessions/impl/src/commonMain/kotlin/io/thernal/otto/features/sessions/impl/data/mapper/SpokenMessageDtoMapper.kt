package io.thernal.otto.features.sessions.impl.data.mapper

import io.thernal.otto.features.sessions.impl.data.model.SpokenMessageDto
import io.thernal.otto.features.sessions.impl.domain.model.SpokenMessage
import kotlin.io.encoding.Base64

internal fun SpokenMessageDto.toSpokenMessage(): SpokenMessage {
    return SpokenMessage(bytes = Base64.decode(data), durationMs = durationMs)
}
