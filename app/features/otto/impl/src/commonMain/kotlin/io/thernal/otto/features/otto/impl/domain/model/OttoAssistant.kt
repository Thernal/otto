package io.thernal.otto.features.otto.impl.domain.model

/**
 * Otto's session on its Mac; [context] is the share of the context window used, 0–100. [isTyping] while it writes its
 * answer to the owner. [hasWindow]: it runs in a window of its own, and [sessionId]'s screen can be watched there.
 */
data class OttoAssistant(
    val macId: String,
    val mac: String,
    val state: OttoAssistantState,
    val context: Int?,
    val lastLine: String?,
    val isTyping: Boolean,
    val sessionId: String? = null,
    val hasWindow: Boolean = false,
)
