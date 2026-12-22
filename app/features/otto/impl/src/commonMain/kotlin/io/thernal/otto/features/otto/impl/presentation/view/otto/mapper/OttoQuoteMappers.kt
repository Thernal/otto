package io.thernal.otto.features.otto.impl.presentation.view.otto.mapper

import io.thernal.otto.features.otto.impl.domain.model.OttoReply
import io.thernal.otto.features.otto.impl.domain.model.OttoReplyAuthor
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoMessageItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoMessageKind
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoQuoteAuthor
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoQuoteItem

/** What a reply quotes of a message — [selected] words of it, else all it shows — and where the message belongs. */
internal fun OttoMessageItem.toOttoReply(selected: String? = null): OttoReply {
    return OttoReply(
        messageId = id,
        text = (selected ?: text).toOttoQuote(),
        author = when (kind) {
            OttoMessageKind.Owner -> OttoReplyAuthor.Owner
            OttoMessageKind.Otto -> OttoReplyAuthor.Otto
            OttoMessageKind.Worker -> OttoReplyAuthor.Worker
            OttoMessageKind.Event -> OttoReplyAuthor.Event
        },
        taskId = replyTaskId,
    )
}

/** What a stored reply shows as a quote. */
internal fun OttoReply.toOttoQuoteItem(): OttoQuoteItem {
    return OttoQuoteItem(
        messageId = messageId,
        author = when (author) {
            OttoReplyAuthor.Owner -> OttoQuoteAuthor.You
            OttoReplyAuthor.Otto -> OttoQuoteAuthor.Otto
            OttoReplyAuthor.Worker -> OttoQuoteAuthor.Worker
            OttoReplyAuthor.Event -> OttoQuoteAuthor.Event
            OttoReplyAuthor.Other -> OttoQuoteAuthor.Other
        },
        text = text,
    )
}

/**
 * Plain words for a quote: markup characters (`**`, backticks, a line's leading `#`, `- ` and `> `) dropped,
 * whitespace collapsed to single spaces, cut to [QUOTE_MAX] characters with an ending `…`.
 */
internal fun String.toOttoQuote(): String {
    val plain = lineSequence()
        .map { line -> line.trimStart().replace(LeadingMarkup, "") }
        .joinToString(separator = " ")
        .replace("**", "")
        .replace("`", "")
        .replace(Whitespace, " ")
        .trim()
    if (plain.length <= QUOTE_MAX) {
        return plain
    }
    return plain.take(QUOTE_MAX - 1).trimEnd() + "…"
}

/** The longest quote the daemon takes. */
internal const val QUOTE_MAX = 280
private val LeadingMarkup = Regex("^(#{1,6}\\s+|[-*]\\s+|>\\s?)+")
private val Whitespace = Regex("\\s+")
