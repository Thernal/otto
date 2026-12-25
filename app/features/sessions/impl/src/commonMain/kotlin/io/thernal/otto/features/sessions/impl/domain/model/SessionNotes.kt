package io.thernal.otto.features.sessions.impl.domain.model

import io.thernal.otto.core.protocol.reply.ReplyLine

/**
 * All that an agent said in its session, by line, with the owner's [comments] on the lines, by the line's place in
 * [lines]: those in [sent] the agent has, the rest wait. [words] go ahead of them all.
 */
data class SessionNotes(
    val messages: List<String>,
    val lines: List<ReplyLine>,
    val comments: Map<Int, String>,
    val sent: Set<Int>,
    val words: String,
) {
    /** Down the lines. */
    val drafts: List<Int> get() = comments.filterValues { text ->
        text.isNotBlank()
    }.keys.filter { it !in sent }.sorted()

    /** With what the agent said since: its lines come after the ones before, whose comments stay where they are. */
    fun with(said: List<SaidMessage>): SessionNotes {
        val new = said.filter { message -> message.id !in messages }
        return copy(
            messages = messages + new.map { message -> message.id },
            lines = lines + new.flatMap { message -> message.lines },
        )
    }

    companion object {
        val Empty = SessionNotes(
            messages = emptyList(),
            lines = emptyList(),
            comments = emptyMap(),
            sent = emptySet(),
            words = "",
        )
    }
}
