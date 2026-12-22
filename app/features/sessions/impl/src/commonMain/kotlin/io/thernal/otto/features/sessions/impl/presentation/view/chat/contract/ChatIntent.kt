package io.thernal.otto.features.sessions.impl.presentation.view.chat.contract

import io.thernal.otto.features.sessions.impl.presentation.view.chat.attachments.contract.ChatAttachmentsIntent
import io.thernal.otto.features.sessions.impl.presentation.view.chat.agent.contract.AgentIntent

sealed interface ChatIntent {
    data class Draft(
        val text: String,
    ) : ChatIntent

    data object Send : ChatIntent

    /** A message that was not sent, again. */
    data class Resend(
        val id: String,
    ) : ChatIntent

    /** A message that was not sent, back in the draft. */
    data class Edit(
        val id: String,
    ) : ChatIntent

    data object Listen : ChatIntent

    data object StopListening : ChatIntent

    /** A long message spoken for the Mac to write down. */
    data object Record : ChatIntent

    data object FinishRecording : ChatIntent

    data object DropRecording : ChatIntent

    /** One of Claude's messages read aloud by the Mac. */
    data class Read(
        val id: String,
    ) : ChatIntent

    data object StopReading : ChatIntent

    /** The turn the agent is on, ended. */
    data object Stop : ChatIntent

    /** Esc, typed into a stuck screen. */
    data object Escape : ChatIntent

    data class Agent(
        val intent: AgentIntent,
    ) : ChatIntent

    data class Attachments(
        val intent: ChatAttachmentsIntent,
    ) : ChatIntent

    data object LoadEarlier : ChatIntent

    data class Option(
        val id: String,
    ) : ChatIntent

    data class Pick(
        val label: String,
    ) : ChatIntent

    data object Next : ChatIntent

    data object Reload : ChatIntent

    /** A slash command chosen from the menu, into the draft. */
    data class Slash(
        val name: String,
    ) : ChatIntent
}
