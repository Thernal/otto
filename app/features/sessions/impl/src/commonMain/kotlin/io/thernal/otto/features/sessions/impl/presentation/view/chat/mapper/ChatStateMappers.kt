package io.thernal.otto.features.sessions.impl.presentation.view.chat.mapper

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import io.thernal.otto.core.presentation.api.compose.state.select
import io.thernal.otto.features.otto.api.domain.model.ottoFileSizeText
import io.thernal.otto.features.sessions.api.domain.model.SessionState
import io.thernal.otto.features.sessions.impl.presentation.view.chat.attachments.contract.CHAT_ATTACHMENTS
import io.thernal.otto.features.sessions.impl.presentation.view.chat.components.ChatBarState
import io.thernal.otto.features.sessions.impl.presentation.view.chat.components.ChatComposerState
import io.thernal.otto.features.sessions.impl.presentation.view.chat.components.ChatComposerTarget
import io.thernal.otto.features.sessions.impl.presentation.view.chat.components.ChatConfirmSheetState
import io.thernal.otto.features.sessions.impl.presentation.view.chat.components.ChatInfoSheetState
import io.thernal.otto.features.sessions.impl.presentation.view.chat.components.ChatPointChoicesState
import io.thernal.otto.features.sessions.impl.presentation.view.chat.components.ChatPointSayState
import io.thernal.otto.features.sessions.impl.presentation.view.chat.components.ChatSubagentsSheetState
import io.thernal.otto.features.sessions.impl.presentation.view.chat.components.ChatThreadState
import io.thernal.otto.features.sessions.impl.presentation.view.chat.contract.ChatState
import io.thernal.otto.features.sessions.impl.presentation.view.chat.dictation.contract.DictationState
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatAskKind
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatAttachedItem
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatMessageItem
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatPhase
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatPointKind
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatReading
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatRole
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatSlashItem
import io.thernal.otto.features.sessions.impl.presentation.view.chat.reading.contract.ReadingState
import io.thernal.otto.features.sessions.impl.presentation.view.chat.recording.contract.RecordingState
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList

@Composable
internal fun State<ChatState>.toChatBarState(): State<ChatBarState> {
    return select { screen ->
        ChatBarState(
            name = screen.agent?.name.orEmpty(),
            state = screen.agent?.state,
            isEnded = screen.isEnded(),
            model = screen.agent?.model,
            parentName = screen.agent?.parentName,
            branch = screen.agent?.branch,
            subagents = screen.agent?.subagents ?: persistentListOf(),
            // Between turns there is nothing for Esc to stop: what it waits on is not its turn.
            canStop = screen.phase == ChatPhase.Working && screen.isInTmux && screen.agent?.isInBackground != true,
            about = screen.agent?.about,
        )
    }
}

/** A session seen once and not reported any more. */
private fun ChatState.isEnded(): Boolean {
    return agent != null && phase == ChatPhase.Gone
}

@Composable
internal fun State<ChatState>.toChatEnded(): State<Boolean> {
    return select { screen -> screen.isEnded() }
}

/** The account the agent's work is on its way to; `null` while it stays. */
@Composable
internal fun State<ChatState>.toChatMovingTo(): State<String?> {
    return select { screen -> screen.agentActions.movingTo }
}

/** The where row's path and whether the agent has its own worktree; `null` until its computer reports it. */
@Composable
internal fun State<ChatState>.toChatWhere(): State<Triple<String, Boolean, String?>?> {
    return select { screen ->
        screen.agent?.let { agent -> Triple(first = agent.path, second = agent.isWorktree, third = agent.computer) }
    }
}

/** A stuck screen starts folded unless a link brought the owner to it; every other point starts open. */
@Composable
internal fun State<ChatState>.toChatPointSayState(): State<ChatPointSayState?> {
    return select { screen ->
        val point = screen.toChatPoint() ?: return@select null
        val isOpenAtFirst = point.kind != ChatPointKind.Screen || point.isLanded
        ChatPointSayState(
            point = point,
            isOpen = isOpenAtFirst != (screen.agentActions.toggledPoint == point.key),
            screen = screen.agentActions.screen,
            picked = screen.picked,
            isAnswering = screen.isAnswering || screen.isSending,
            isEnded = screen.isEnded(),
        )
    }
}

/** What is answered by picking one: a question that takes several is picked in the thread, a failure's keys too. */
@Composable
internal fun State<ChatState>.toChatPointChoicesState(): State<ChatPointChoicesState> {
    return select { screen ->
        val point = screen.toChatPoint()?.takeIf { point ->
            val isPicked = when (point.kind) {
                ChatPointKind.Question, ChatPointKind.Choice, ChatPointKind.Permission, ChatPointKind.Screen ->
                    !point.isMultiSelect

                ChatPointKind.Reply, ChatPointKind.Failure, ChatPointKind.Done -> false
            }
            isPicked && (point.choices.isNotEmpty() || point.escapeKeys != null)
        }
        ChatPointChoicesState(point = point)
    }
}

@Composable
internal fun State<ChatState>.toChatInfoSheetState(): State<ChatInfoSheetState> {
    return select { screen -> ChatInfoSheetState(agent = screen.agent.takeIf { screen.agentActions.isInfoShown }) }
}

/** The sheet of the agents it started, open as long as the owner left it so, even while one of them is open on top. */
@Composable
internal fun State<ChatState>.toChatSubagentsSheetState(): State<ChatSubagentsSheetState> {
    return select { screen ->
        val agent = screen.agent
        ChatSubagentsSheetState(
            isVisible = screen.agentActions.isSubagentsShown && agent != null,
            parentName = agent?.name.orEmpty(),
            subagents = agent?.subagents ?: persistentListOf(),
        )
    }
}

@Composable
internal fun State<ChatState>.toChatConfirmSheetState(): State<ChatConfirmSheetState> {
    return select { screen ->
        ChatConfirmSheetState(
            confirm = screen.agentActions.confirm,
            name = screen.agent?.name.orEmpty(),
            branch = screen.agent?.branch,
            isWorktree = screen.agent?.isWorktree == true,
            childCount = screen.agent?.childCount ?: 0,
            descendantCount = screen.agent?.descendantCount ?: 0,
            isClosingChildren = screen.agentActions.isClosingChildren,
            gitStatus = screen.agentActions.gitStatus,
        )
    }
}

@Composable
internal fun State<ChatState>.toChatThreadState(): State<ChatThreadState> {
    return select { screen ->
        val outgoing = screen.outgoing.map { message -> message.toChatMessageItem() }
        ChatThreadState(
            messages = (screen.messages.withReading(screen.reading) + outgoing).toImmutableList(),
            hasEarlier = screen.before != null,
            isLoadingEarlier = screen.isLoadingEarlier,
            isLoaded = screen.isLoaded,
            hasFailed = screen.hasFailed,
            pointKey = screen.toChatPoint()?.key,
        )
    }
}

/** Claude's messages say where they are in being read aloud, where the phone can play it. */
private fun List<ChatMessageItem>.withReading(reading: ReadingState): List<ChatMessageItem> {
    if (reading == ReadingState.Unavailable) {
        return this
    }
    return map { message ->
        if (message.role != ChatRole.Assistant) {
            return@map message
        }
        val read = when {
            reading !is ReadingState.Reading || reading.messageId != message.id -> ChatReading.Idle
            reading.isPlaying -> ChatReading.Playing
            else -> ChatReading.Fetching
        }
        message.copy(reading = read)
    }
}

/**
 * A session that ended, or runs outside tmux, takes no typing from the phone; a reply or an answer it waits for goes
 * through the database, wherever it runs. What takes typing takes speech too, where the phone has a recognizer, and
 * a recording for the Mac, where the phone has a microphone. A session that is there, outside tmux, says so while it
 * takes no typing; one not reported yet does not.
 */
@Composable
internal fun State<ChatState>.toChatComposerState(): State<ChatComposerState> {
    return select { screen ->
        val isThere = screen.agent != null && screen.phase != ChatPhase.Gone
        val canCommand = screen.isInTmux && isThere
        val target = screen.toChatComposerTarget()
        val isAskedForText = screen.ask?.kind == ChatAskKind.Reply || screen.ask?.kind == ChatAskKind.Question
        val canType = canCommand || isAskedForText
        ChatComposerState(
            target = target,
            name = screen.agent?.name.orEmpty(),
            canType = canType,
            isOutsideTmux = isThere && !screen.isInTmux && !canType,
            canListen = canType && screen.dictation != DictationState.Unavailable &&
                (!screen.isRecordingChosen || screen.recording == RecordingState.Unavailable),
            isListening = screen.dictation is DictationState.Listening,
            canRecord = canType && screen.recording != RecordingState.Unavailable &&
                (screen.isRecordingChosen || screen.dictation == DictationState.Unavailable),
            isRecording = screen.recording is RecordingState.Recording,
            isTranscribing = screen.recording is RecordingState.Transcribing,
            isSending = screen.isSending || screen.isAnswering,
            canAttach = canCommand && target == ChatComposerTarget.Session,
            isFull = screen.attachments.items.size >= CHAT_ATTACHMENTS,
        )
    }
}

/** The photos and files on the next message, as their cards show them. */
@Composable
internal fun State<ChatState>.toChatAttached(): State<ImmutableList<ChatAttachedItem>> {
    return select { screen ->
        screen.attachments.items
            .map { item ->
                ChatAttachedItem(
                    id = item.id,
                    name = item.name,
                    isPhoto = item.isPhoto,
                    size = item.size?.let(::ottoFileSizeText).orEmpty(),
                    percent = item.percent,
                    isFailed = item.isFailed,
                )
            }
            .toImmutableList()
    }
}

/** The `/` menu for the draft, as [slashMenu] has it. */
@Composable
internal fun State<ChatState>.toChatSlashMenu(): State<ImmutableList<ChatSlashItem>> {
    return select { screen -> screen.slashMenu() }
}

/**
 * The slash commands for what follows the draft's `/`, while it is one word and the words go to the session: those
 * that begin with it first, then those that hold it (`sync` finds `git:sync`); none once it names one whole.
 */
internal fun ChatState.slashMenu(): ImmutableList<ChatSlashItem> {
    val typed = draft.takeIf { text -> text.startsWith("/") && text.none(Char::isWhitespace) }
        ?.drop(1)
        ?.lowercase()
    val isToSession = agent != null && phase != ChatPhase.Gone && isInTmux &&
        toChatComposerTarget() == ChatComposerTarget.Session
    if (typed == null || !isToSession || slash.commands.any { command -> command.name.lowercase() == typed }) {
        return persistentListOf()
    }
    val (starting, holding) = slash.commands
        .filter { command -> command.name.lowercase().contains(typed) }
        .partition { command -> command.name.lowercase().startsWith(typed) }
    return (starting + holding)
        .take(SLASH_SHOWN)
        .map { command ->
            ChatSlashItem(
                name = command.name,
                description = command.description,
                source = command.source,
                isDialog = command.isDialog,
            )
        }
        .toImmutableList()
}

/** What the composer's words are now, as [ChatState] sends them. */
private fun ChatState.toChatComposerTarget(): ChatComposerTarget {
    val state = agent?.state
    val isAtPoint = agent?.point != null && (state == SessionState.Asks || state == SessionState.Permission)
    return when {
        state == SessionState.Stuck -> ChatComposerTarget.Terminal
        ask?.kind == ChatAskKind.Reply -> ChatComposerTarget.Reply
        ask?.kind == ChatAskKind.Question || isAtPoint -> ChatComposerTarget.Answer
        else -> ChatComposerTarget.Session
    }
}

@Composable
internal fun State<ChatState>.toChatDraft(): State<String> {
    return select { screen -> screen.draft }
}

/** The `/` menu's rows, at most: a menu, not a catalogue. */
private const val SLASH_SHOWN = 40
