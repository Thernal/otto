package io.thernal.otto.desktop.reply

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** A message of an agent. */
data class SaidMessage(val id: String, val text: String)

/** What an agent said last, by line, with the owner's comments on the lines, by the line's index. */
@Stable
class Reply {
    private val texts = mutableStateMapOf<Int, String>()
    private var ids: Set<String> = emptySet()

    var lines by mutableStateOf<List<ReplyLine>>(emptyList())
        private set

    /** The lines whose comment the agent has. */
    var sent by mutableStateOf<Set<Int>>(emptySet())
        private set

    /** The line whose comment is being written. */
    var writing by mutableStateOf<Int?>(null)
        private set

    /** What is sent ahead of all the comments. */
    var words by mutableStateOf("")
    var isPromptFocused by mutableStateOf(false)
    var isSending by mutableStateOf(false)

    /** The keyboard is the comments', not the terminal's. */
    val isTyping: Boolean get() = writing != null || isPromptFocused

    val comments: Map<Int, String> get() = texts

    /** All that is written and not sent, down the lines. */
    val unsent: List<Int> get() = texts.filterValues { it.isNotBlank() }.keys.filter { it !in sent }.sorted()

    /** The comments kept and not sent, the one being written not among them. */
    val drafts: List<Int> get() = unsent.filter { it != writing }

    /**
     * Takes what the agent said since. A new turn takes the place of the one before, unless comments on that one wait:
     * then its lines come after them, and the comments stay where they are.
     */
    fun take(messages: List<SaidMessage>) {
        val new = messages.filter { it.id !in ids }
        if (new.isEmpty()) return
        val isOver = new.size == messages.size && unsent.isEmpty() && writing == null
        if (isOver) {
            texts.clear()
            sent = emptySet()
            ids = emptySet()
        }
        ids = ids + new.map { it.id }
        lines = (if (isOver) emptyList() else lines) + new.flatMap { replyLines(it.text) }
    }

    /** Opens the comment of [line], keeping the one that was open; a sent one is not written again. */
    fun write(line: Int) {
        leave()
        if (line !in sent && line in lines.indices) writing = line
    }

    fun type(line: Int, text: String) {
        texts[line] = text
    }

    /** Closes the comment being written: what it says stays as a draft, an empty one goes. */
    fun leave() {
        writing?.let { line -> if (texts[line].isNullOrBlank()) texts.remove(line) }
        writing = null
    }

    fun remove(line: Int) {
        texts.remove(line)
        if (writing == line) writing = null
    }

    fun markSent(numbers: Collection<Int>) {
        sent = sent + numbers
    }
}
