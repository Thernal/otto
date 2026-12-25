package io.thernal.otto.features.sessions.impl.presentation.view.group.notes

import io.thernal.otto.core.domain.safecall.safeCall
import io.thernal.otto.core.presentation.api.logic.Logic
import io.thernal.otto.core.presentation.api.store.scope.StoreScope
import io.thernal.otto.core.presentation.api.store.scope.launch
import io.thernal.otto.core.presentation.api.store.scope.setState
import io.thernal.otto.core.presentation.api.string.ui
import io.thernal.otto.core.protocol.reply.commentsMessage
import io.thernal.otto.features.commands.api.domain.model.CommandName
import io.thernal.otto.features.commands.api.domain.model.CommandOutcome
import io.thernal.otto.features.commands.api.domain.repository.CommandSharedRepository
import io.thernal.otto.features.sessions.impl.domain.model.SessionNotes
import io.thernal.otto.features.sessions.impl.domain.repository.SessionNotesRepository
import io.thernal.otto.features.sessions.impl.domain.repository.SessionRepository
import io.thernal.otto.features.sessions.impl.presentation.view.group.contract.GroupEffect
import io.thernal.otto.features.sessions.impl.presentation.view.group.notes.contract.GroupNotesIntent
import io.thernal.otto.features.sessions.impl.presentation.view.group.notes.contract.GroupNotesState
import kotlin.time.Duration.Companion.seconds
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.collections.immutable.toImmutableSet
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import otto.features.sessions.impl.generated.resources.Res
import otto.features.sessions.impl.generated.resources.group_notes_unread
import otto.features.sessions.impl.generated.resources.sessions_not_sent
import otto.features.sessions.impl.generated.resources.sessions_rejected
import otto.features.sessions.impl.generated.resources.sessions_unanswered

/**
 * The owner's comments on the lines of what the shown agent of the computer [macId] said, each sent alone or all as one
 * message. What it said is read while a line is to be chosen: at first all of it, then what came since.
 */
internal class GroupNotesLogic(
    private val macId: String,
    private val sessionRepository: SessionRepository,
    private val commandSharedRepository: CommandSharedRepository,
    private val sessionNotesRepository: SessionNotesRepository,
) : Logic<GroupNotesState, GroupNotesIntent, GroupEffect> {
    private typealias Scope = StoreScope<GroupNotesState, GroupEffect>

    private var sessionId: String? = null
    private var reading: Job? = null

    /** Its screen was drawn since it was last read. */
    private var isDrawn = false

    override fun Scope.onIntent(intent: GroupNotesIntent) {
        when (intent) {
            is GroupNotesIntent.Show -> show(id = intent.sessionId)

            GroupNotesIntent.Drawn -> isDrawn = true

            GroupNotesIntent.Choose -> choose(isChoosing = !state.isChoosing)

            is GroupNotesIntent.Write -> write(line = intent.line)

            is GroupNotesIntent.Move -> move(by = intent.by)

            is GroupNotesIntent.Type -> state.writing?.let { line ->
                change { copy(comments = comments + (line to intent.text)) }
            }

            GroupNotesIntent.Keep -> leave()

            is GroupNotesIntent.Delete -> {
                if (state.writing == intent.line) {
                    setState { copy(writing = null) }
                }
                change { copy(comments = comments - intent.line) }
            }

            is GroupNotesIntent.TypeWords -> change { copy(words = intent.text) }

            GroupNotesIntent.List -> setState { copy(isListed = !isListed) }

            is GroupNotesIntent.SendOne -> {
                if (state.writing == intent.line) {
                    leave()
                }
                send(isAll = false) { drafts.filter { line -> line == intent.line } }
            }

            GroupNotesIntent.SendAll -> {
                leave()
                send(isAll = true) { drafts }
            }
        }
    }

    private fun Scope.show(id: String?) {
        if (id == sessionId) {
            return
        }
        leave()
        reading?.cancel()
        sessionId = id
        setState { GroupNotesState() }
        change { this }
    }

    private fun Scope.choose(isChoosing: Boolean) {
        leave()
        reading?.cancel()
        setState { copy(isChoosing = isChoosing, isReading = false) }
        val id = sessionId
        if (isChoosing && id != null) {
            reading = launch {
                read(id = id)
                while (true) {
                    delay(ReadsEvery)
                    if (isDrawn) {
                        read(id = id)
                    }
                }
            }
        }
    }

    /** One that fails with nothing to choose from ends the choosing; a later one is tried again. */
    private suspend fun Scope.read(id: String) {
        isDrawn = false
        val known = notes(id).messages.lastOrNull()
        setState { copy(isReading = lines.isEmpty()) }
        val said = safeCall { sessionRepository.said(macId = macId, sessionId = id, after = known) }
        if (sessionId != id) {
            return
        }
        setState { copy(isReading = false) }
        said.onSuccess { messages -> change { with(said = messages) } }
            .onFailure { failure ->
                isDrawn = true
                if (state.lines.isEmpty()) {
                    emit(GroupEffect.Failed(reason = Res.string.group_notes_unread.ui(failure.message.orEmpty())))
                    choose(isChoosing = false)
                }
            }
    }

    /** A sent one is not written again. */
    private fun Scope.write(line: Int) {
        leave()
        if (line in state.lines.indices && line !in state.sent) {
            setState { copy(writing = line, isListed = false) }
            change { this }
        }
    }

    private fun Scope.move(by: Int) {
        val from = state.writing ?: return
        val to = generateSequence(from + by) { line -> line + by }
            .takeWhile { line -> line in state.lines.indices }
            .firstOrNull { line -> line !in state.comments }
            ?: return
        setState { copy(writing = to) }
        change {
            val moved = comments[from]?.let { text -> mapOf(to to text) }.orEmpty()
            copy(comments = comments - from + moved)
        }
    }

    private fun Scope.leave() {
        val line = state.writing ?: return
        setState { copy(writing = null) }
        change {
            if (comments[line].isNullOrBlank()) {
                copy(comments = comments - line)
            } else {
                this
            }
        }
    }

    private fun Scope.send(
        isAll: Boolean,
        pick: SessionNotes.() -> List<Int>,
    ) {
        val id = sessionId ?: return
        val notes = notes(id)
        val picked = notes.pick()
        if (picked.isEmpty() || state.isSending) {
            return
        }
        setState { copy(isSending = true) }
        launch {
            val text = commentsMessage(
                comments = picked.mapNotNull { line ->
                    notes.lines.getOrNull(line)?.let { said -> said.raw to notes.comments[line].orEmpty() }
                },
                words = if (isAll) {
                    notes.words
                } else {
                    ""
                },
            )
            val outcome = safeCall {
                commandSharedRepository.run(
                    macId = macId,
                    name = CommandName.AgentType,
                    args = mapOf("sessionId" to id, "text" to text),
                )
            }
                .getOrNull()
            setState { copy(isSending = false) }
            if (outcome is CommandOutcome.Done) {
                sent(id = id, picked = picked, isAll = isAll)
            } else {
                emit(GroupEffect.Failed(reason = outcome.reason()))
            }
        }
    }

    /** Another session may be shown by now: its own notes are changed. */
    private fun Scope.sent(
        id: String,
        picked: List<Int>,
        isAll: Boolean,
    ) {
        change(id = id) {
            copy(
                sent = sent + picked,
                words = if (isAll) {
                    ""
                } else {
                    words
                },
            )
        }
        if (isAll && sessionId == id) {
            setState { copy(isListed = false) }
            choose(isChoosing = false)
        }
    }

    private fun CommandOutcome?.reason() = when (this) {
        is CommandOutcome.Failed -> Res.string.sessions_rejected.ui(error)
        is CommandOutcome.Rejected -> Res.string.sessions_rejected.ui(error)
        CommandOutcome.Unanswered -> Res.string.sessions_unanswered.ui()
        is CommandOutcome.Done, null -> Res.string.sessions_not_sent.ui()
    }

    private fun notes(id: String): SessionNotes = sessionNotesRepository.notes(macId = macId, sessionId = id)

    private fun Scope.change(by: SessionNotes.() -> SessionNotes) {
        sessionId?.let { id -> change(id = id, by = by) }
    }

    /** Changes what is kept of the session [id], and what is shown of it. */
    private fun Scope.change(
        id: String,
        by: SessionNotes.() -> SessionNotes,
    ) {
        val notes = notes(id).by()
        sessionNotesRepository.keep(macId = macId, sessionId = id, notes = notes)
        if (id == sessionId) {
            setState {
                copy(
                    lines = if (notes.lines.size == lines.size) {
                        lines
                    } else {
                        notes.lines.toImmutableList()
                    },
                    comments = notes.comments.toImmutableMap(),
                    drafts = notes.drafts.filter { line -> line != writing }.toImmutableList(),
                    sent = notes.sent.toImmutableSet(),
                    words = notes.words,
                )
            }
        }
    }
}

/** While a line is to be chosen, what was said since is read this often, when its screen changed. */
private val ReadsEvery = 4.seconds
