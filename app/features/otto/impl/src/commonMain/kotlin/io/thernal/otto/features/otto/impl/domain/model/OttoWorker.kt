package io.thernal.otto.features.otto.impl.domain.model

/** A Claude Code session working on a task, on the Mac [macId]; [isTyping] while it writes its report. */
data class OttoWorker(
    val sessionId: String,
    val macId: String,
    val alias: String,
    val project: String,
    val state: OttoWorkerState,
    val lastLine: String?,
    val isTyping: Boolean,
)
