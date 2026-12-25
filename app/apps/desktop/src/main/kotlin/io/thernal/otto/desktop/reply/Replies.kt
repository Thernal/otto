package io.thernal.otto.desktop.reply

import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateMapOf
import io.thernal.otto.core.daemon.CommandResult
import io.thernal.otto.desktop.home.HomeState
import io.thernal.otto.desktop.home.HomeTerm
import io.thernal.otto.desktop.home.TermKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** The agents' last replies, by their terminal's key: read from the daemon, commented on here, sent back through it. */
@Stable
class Replies(
    private val scope: CoroutineScope,
    private val state: HomeState,
    private val command: suspend (String, Map<String, String>) -> CommandResult,
) {
    private val held = mutableStateMapOf<String, Reply>()

    /** Why a terminal's reply could not be read. */
    private val problems = mutableStateMapOf<String, String>()
    private val json = Json { ignoreUnknownKeys = true }

    fun of(term: HomeTerm): Reply? = held[term.key]

    fun problemOf(term: HomeTerm): String? = problems[term.key]

    /** Whether [term]'s replies can be commented on: Claude Code's are, a shell has none. */
    fun isFor(term: HomeTerm): Boolean = term.sessionId != null && term.macId != null && term.kind == TermKind.Claude

    /** Opens the reply of [term] in its terminal's place, or the terminal again. */
    fun toggle(groupKey: String, term: HomeTerm) {
        if (state.shownReply == term.key) close(term) else open(groupKey, term)
    }

    fun open(groupKey: String, term: HomeTerm) {
        if (!isFor(term)) return
        state.showReply(group = groupKey, term = term.key)
        scope.launch { read(term) }
    }

    fun close(term: HomeTerm) {
        of(term)?.leave()
        state.closeReply()
    }

    /** What Esc does on the reply's page: the comment being written is left first, then the page. */
    fun escape(term: HomeTerm) {
        val reply = of(term)
        if (reply?.writing != null) reply.leave() else close(term)
    }

    /** Opens the reply of [term] at the line its terminal shows as [row], a comment on it already open. */
    fun openAt(groupKey: String, term: HomeTerm, row: String) {
        if (!isFor(term) || row.isBlank()) return
        scope.launch {
            read(term)
            val line = of(term)?.let { reply -> lineShownAs(row, reply.lines) }
            when {
                line != null -> {
                    of(term)?.write(line)
                    state.showReply(group = groupKey, term = term.key)
                }
                else -> state.say(problemOf(term) ?: "That line is not in its last reply")
            }
        }
    }

    /** Reads [term]'s last reply again. One with comments not sent yet stays, whatever the agent said since. */
    suspend fun read(term: HomeTerm) {
        if (!isFor(term) || of(term)?.unsent?.isNotEmpty() == true) return
        when (val result = command("lastReply", argsOf(term))) {
            is CommandResult.Done -> {
                val said = runCatching { json.decodeFromString(Said.serializer(), result.message) }.getOrNull()?.messages.orEmpty()
                val id = said.joinToString(" ") { it.id }
                problems.remove(term.key)
                // Asked again meanwhile, or written on: what is there stays.
                if (of(term)?.id != id && of(term)?.unsent.isNullOrEmpty() && of(term)?.writing == null) {
                    held[term.key] = Reply(id = id, lines = replyLines(said.map { it.text }))
                }
            }
            is CommandResult.Failed -> if (of(term) == null) problems[term.key] = "Its last reply could not be read: ${result.reason}"
        }
    }

    /** Sends every comment of [term]'s reply as one message, the owner's own words first. */
    fun sendAll(term: HomeTerm) {
        val reply = of(term) ?: return
        reply.leave()
        send(term, reply, reply.unsent, reply.words) { reply.words = "" }
    }

    /** Sends the comment on [line] alone; the others stay. */
    fun sendOne(term: HomeTerm, line: Int) {
        val reply = of(term) ?: return
        if (reply.writing == line) reply.leave()
        send(term, reply, listOf(line).filter { it in reply.unsent })
    }

    private fun send(term: HomeTerm, reply: Reply, numbers: List<Int>, words: String = "", onSent: () -> Unit = {}) {
        if (numbers.isEmpty() || reply.isSending) return
        // Typed into a question's menu, the message would answer it.
        if (term.state.isOwners) {
            state.say("It asks you something first: the comments stay here")
            return
        }
        val text = commentsMessage(lines = reply.lines, comments = reply.comments, numbers = numbers, words = words)
        reply.isSending = true
        scope.launch {
            val result = try {
                command("agentType", argsOf(term) + ("text" to text))
            } finally {
                reply.isSending = false
            }
            when (result) {
                is CommandResult.Done -> {
                    reply.markSent(numbers)
                    onSent()
                    if (reply.unsent.isEmpty() && reply.writing == null && state.shownReply == term.key) state.closeReply()
                }
                is CommandResult.Failed -> state.say("Not sent: ${result.reason}")
            }
        }
    }

    private fun argsOf(term: HomeTerm): Map<String, String> = mapOf("macId" to term.macId.orEmpty(), "sessionId" to term.sessionId.orEmpty())

    /** `lastReply`'s output. */
    @Serializable
    private data class Said(val messages: List<Message> = emptyList()) {
        @Serializable
        data class Message(val id: String, val text: String)
    }
}
