package io.thernal.otto.features.sessions.impl.presentation.view.chat.slash.contract

sealed interface SlashEffect {
    /** The draft with the command chosen. */
    data class Chosen(
        val draft: String,
    ) : SlashEffect
}
