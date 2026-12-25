package io.thernal.otto.desktop.reply

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** An agent's last reply with the owner's comments on its lines, by the line's number from 1. [id] tells it from the next one. */
@Stable
class Reply(val id: String, val lines: List<ReplyLine>) {
    private val texts = mutableStateMapOf<Int, String>()

    /** The lines whose comment the agent has. */
    var sent by mutableStateOf<Set<Int>>(emptySet())
        private set

    /** The line whose comment is being written. */
    var writing by mutableStateOf<Int?>(null)
        private set

    /** The line the keyboard is on: at first the last message's own first, which is where the answer begins. */
    var at by mutableStateOf(lines.indexOfLast { it.isFirst } + 1)
        private set

    /** What is sent ahead of all the comments. */
    var words by mutableStateOf("")
    var isSending by mutableStateOf(false)

    val comments: Map<Int, String> get() = texts

    /** The comments kept and not sent, the one being written not among them. */
    val drafts: List<Int> get() = unsent.filter { it != writing }

    /** All that is written and not sent. */
    val unsent: List<Int> get() = texts.filterValues { it.isNotBlank() }.keys.filter { it !in sent }.sorted()

    /** Opens the comment of [line], keeping the one that was open; a sent one is not written again. */
    fun write(line: Int) {
        leave()
        at = line.coerceIn(1, lines.size.coerceAtLeast(1))
        if (line !in sent && line in 1..lines.size) writing = line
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

    fun move(by: Int) {
        if (lines.isNotEmpty()) at = (at + by).coerceIn(1, lines.size)
    }

    fun markSent(numbers: Collection<Int>) {
        sent = sent + numbers
    }
}
