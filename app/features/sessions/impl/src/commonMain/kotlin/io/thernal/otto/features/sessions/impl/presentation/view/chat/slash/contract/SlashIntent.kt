package io.thernal.otto.features.sessions.impl.presentation.view.chat.slash.contract

sealed interface SlashIntent {
    /** `/` was typed: the commands are read, unless they were. */
    data object Ask : SlashIntent

    data class Choose(
        val name: String,
    ) : SlashIntent
}
