package io.thernal.otto.features.otto.impl.domain.model

/**
 * Otto's session on its Mac; [context] is the share of the context window used, 0–100. [isTyping] while it writes its
 * answer to the owner.
 */
data class OttoAssistant(
    val macId: String,
    val mac: String,
    val state: OttoAssistantState,
    val context: Int?,
    val lastLine: String?,
    val isTyping: Boolean,
)
