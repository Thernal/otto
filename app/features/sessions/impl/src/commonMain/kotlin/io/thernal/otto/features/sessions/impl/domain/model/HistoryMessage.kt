package io.thernal.otto.features.sessions.impl.domain.model

data class HistoryMessage(
    val id: String,
    val role: HistoryRole,
    val text: String,
    val at: Long,
    val via: HistoryVia? = null,
)
