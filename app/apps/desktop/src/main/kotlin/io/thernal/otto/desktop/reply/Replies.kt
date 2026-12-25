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

/** What the agents said, by their terminal's key: read from the daemon, commented on over the terminal, sent back through it. */
@Stable
class Replies(
    private val scope: CoroutineScope,
    private val state: HomeState,
    private val command: suspend (String, Map<String, String>) -> CommandResult,
) {
    private val held = mutableStateMapOf<String, Reply>()
    private val json = Json { ignoreUnknownKeys = true }

    /** What [term] said, once it was read. */
    fun of(term: HomeTerm): Reply? = held[term.key]

    /** Reads what [term] said since it was last read; a shell says nothing, nor does an agent whose daemon is too old to tell. */
    suspend fun read(term: HomeTerm) {
        if (term.sessionId == null || term.macId == null || term.kind != TermKind.Claude) return
        val result = command("replies", argsOf(term) + listOfNotNull(of(term)?.lastId?.let { "after" to it })) as? CommandResult.Done ?: return
        val said = runCatching { json.decodeFromString(Said.serializer(), result.message) }.getOrNull() ?: return
        held.getOrPut(term.key) { Reply() }.take(said.messages.map { SaidMessage(id = it.id, text = it.text) })
    }

    /** Sends every comment on what [term] said as one message, the owner's own words first. */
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
        val comments = numbers.map { line -> reply.lines[line].raw to reply.comments[line].orEmpty() }
        reply.isSending = true
        scope.launch {
            val result = try {
                command("agentType", argsOf(term) + ("text" to commentsMessage(comments = comments, words = words)))
            } finally {
                reply.isSending = false
            }
            when (result) {
                is CommandResult.Done -> {
                    reply.markSent(numbers)
                    onSent()
                }
                is CommandResult.Failed -> state.say("Not sent: ${result.reason}")
            }
        }
    }

    private fun argsOf(term: HomeTerm): Map<String, String> = mapOf("macId" to term.macId.orEmpty(), "sessionId" to term.sessionId.orEmpty())

    /** `replies`' output. */
    @Serializable
    private data class Said(val messages: List<Message> = emptyList()) {
        @Serializable
        data class Message(val id: String, val text: String)
    }
}
