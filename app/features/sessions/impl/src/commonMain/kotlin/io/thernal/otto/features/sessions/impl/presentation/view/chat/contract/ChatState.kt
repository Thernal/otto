package io.thernal.otto.features.sessions.impl.presentation.view.chat.contract

import io.thernal.otto.features.sessions.api.presentation.navigation.SessionAnchor
import io.thernal.otto.features.sessions.impl.presentation.view.chat.agent.contract.AgentState
import io.thernal.otto.features.sessions.impl.presentation.view.chat.attachments.contract.ChatAttachmentsState
import io.thernal.otto.features.sessions.impl.presentation.view.chat.dictation.contract.DictationState
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatAgent
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatAsk
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatMessageItem
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatOutgoing
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatPhase
import io.thernal.otto.features.sessions.impl.presentation.view.chat.reading.contract.ReadingState
import io.thernal.otto.features.sessions.impl.presentation.view.chat.recording.contract.RecordingState
import io.thernal.otto.features.sessions.impl.presentation.view.chat.slash.contract.SlashState
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf

/**
 * [anchor]: where a link brought the owner. [agent] stays as last reported once the session is gone.
 * [messages] the newest last; [before] is where the older ones go on, `null` once the first is loaded. [outgoing]:
 * what the phone sent that the transcript does not show yet, shown after them. [ask] is the session's oldest open
 * ask; a question's [answers] so far, one per question answered, and the labels [picked] for the one asked now when
 * it takes several. [isSending]: a command to the agent on its way. [attachments]: the photos and files on the next
 * message. [slash]: the session's slash commands, read once `/` is first typed.
 */
data class ChatState(
    val anchor: SessionAnchor? = null,
    val agent: ChatAgent? = null,
    val agentActions: AgentState = AgentState(),
    val phase: ChatPhase = ChatPhase.Gone,
    val isInTmux: Boolean = false,
    val messages: ImmutableList<ChatMessageItem> = persistentListOf(),
    val before: String? = null,
    val isLoaded: Boolean = false,
    val hasFailed: Boolean = false,
    val isLoadingEarlier: Boolean = false,
    val outgoing: ImmutableList<ChatOutgoing> = persistentListOf(),
    val draft: String = "",
    val isSending: Boolean = false,
    val ask: ChatAsk? = null,
    val answers: ImmutableList<String> = persistentListOf(),
    val picked: ImmutableSet<String> = persistentSetOf(),
    val isAnswering: Boolean = false,
    val dictation: DictationState = DictationState.Idle,
    val recording: RecordingState = RecordingState.Idle,
    val reading: ReadingState = ReadingState.Idle,
    val isRecordingChosen: Boolean = false,
    val attachments: ChatAttachmentsState = ChatAttachmentsState(),
    val slash: SlashState = SlashState(),
)
