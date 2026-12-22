package io.thernal.otto.features.sessions.impl.presentation.view.chat.slash.contract

import io.thernal.otto.features.sessions.impl.domain.model.SlashCommand
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/** The session's slash commands; [isAsked] once `/` was typed and while they are read, so they are asked once. */
data class SlashState(
    val commands: ImmutableList<SlashCommand> = persistentListOf(),
    val isAsked: Boolean = false,
)
