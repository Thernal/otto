package io.thernal.otto.desktop.desk

import io.thernal.otto.core.daemon.ChatReplyTo

/** The most characters a quote carries; the daemon cuts at the same length. */
internal const val QUOTE_MAX = 280

/**
 * [raw] as the words of a quote: markdown marks dropped (`**`, `` ` ``, a leading `#`, `- ` or `> `), whitespace
 * collapsed to single spaces, at most [QUOTE_MAX] characters, ending with `…` when cut.
 */
internal fun quoteWords(raw: String): String {
    val plain = raw.lineSequence()
        .map { line -> line.trimStart().replace(LineMark, "") }
        .joinToString(" ")
        .replace("**", "")
        .replace("`", "")
    return plain.collapse().cut()
}

/** [selected] exactly as the owner chose it, whitespace collapsed and cut like any quote. */
internal fun quoteSelection(selected: String): String = selected.collapse().cut()

/**
 * The quote of this message — all of it, or only the [selected] part — to answer: its words (or, for the owner's
 * message of files only, the first file's name), its author and the task it belongs to. A line the daemon has no
 * archive id for (the question a task waits on) cannot be answered: `null`.
 */
internal fun DeskMessage.toQuote(selected: String? = null): ChatReplyTo? {
    if (id.startsWith(WAITING_PREFIX)) {
        return null
    }
    val words = selected?.takeIf { it.isNotBlank() }?.let(::quoteSelection)
        ?: quoteWords(text).ifEmpty { attachments.firstOrNull()?.name.orEmpty() }
    if (words.isEmpty()) {
        return null
    }
    return ChatReplyTo(messageId = id, text = words, author = kind.author(), taskId = taskId)
}

/** How an author is named on a quote: `You`, `Otto`, `Worker`, `Event`; one the app does not know is `Message`. */
internal fun String.authorLabel(): String = when (this) {
    "owner" -> "You"
    "otto" -> "Otto"
    "worker" -> "Worker"
    "event" -> "Event"
    else -> "Message"
}

private fun DeskMessageKind.author(): String = when (this) {
    DeskMessageKind.Owner -> "owner"
    DeskMessageKind.Otto -> "otto"
    DeskMessageKind.Event -> "event"
}

private fun String.collapse(): String = trim().replace(Spaces, " ")

private fun String.cut(): String = if (length <= QUOTE_MAX) this else take(QUOTE_MAX - 1).trimEnd() + "…"

private val LineMark = Regex("^(#{1,6}\\s+|[-*]\\s+|>\\s?)")
private val Spaces = Regex("\\s+")
private const val WAITING_PREFIX = "waiting:"
