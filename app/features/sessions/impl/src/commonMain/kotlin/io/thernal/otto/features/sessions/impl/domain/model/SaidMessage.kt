package io.thernal.otto.features.sessions.impl.domain.model

import io.thernal.otto.core.protocol.reply.ReplyLine

data class SaidMessage(
    val id: String,
    val lines: List<ReplyLine>,
)
