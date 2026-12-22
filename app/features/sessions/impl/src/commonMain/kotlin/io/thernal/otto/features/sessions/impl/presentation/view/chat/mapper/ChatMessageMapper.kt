package io.thernal.otto.features.sessions.impl.presentation.view.chat.mapper

import io.thernal.otto.core.designsystem.foundation.format.clock
import io.thernal.otto.features.sessions.api.domain.model.SessionState
import io.thernal.otto.features.sessions.impl.domain.model.HistoryMessage
import io.thernal.otto.features.sessions.impl.domain.model.HistoryRole
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatDelivery
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatMessageItem
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatOutgoing
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatPhase
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatRole
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.datetime.TimeZone
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

internal fun List<HistoryMessage>.toChatMessageItems(timeZone: TimeZone): List<ChatMessageItem> {
    return map { message ->
        ChatMessageItem(
            id = message.id,
            role = when (message.role) {
                HistoryRole.User -> ChatRole.User
                HistoryRole.Assistant -> ChatRole.Assistant
                HistoryRole.Tool -> ChatRole.Tool
                HistoryRole.Command -> ChatRole.Command
            },
            text = message.text,
            time = message.at.toChatTime(timeZone = timeZone),
            via = message.via,
        )
    }
}

/** The words, then each photo's or file's name on a line of its own. */
internal fun ChatOutgoing.toChatMessageItem(): ChatMessageItem {
    val shown = (listOf(text) + files).filter { line -> line.isNotEmpty() }.joinToString(separator = "\n")
    return ChatMessageItem(id = id, role = ChatRole.User, text = shown, time = time, delivery = delivery)
}

/** The words as a message on its way; [number] tells apart those sent within one millisecond. */
internal fun String.toOutgoing(
    sentAt: Long,
    timeZone: TimeZone,
    number: Int = 0,
): ChatOutgoing {
    return ChatOutgoing(
        id = "$OUTGOING$sentAt" + if (number == 0) {
            ""
        } else {
            ":$number"
        },
        text = this,
        sentAt = sentAt,
        time = sentAt.toChatTime(timeZone = timeZone),
        delivery = ChatDelivery.Sending,
    )
}

/** `11:44`: epoch milliseconds on the phone's clock face. */
internal fun Long.toChatTime(timeZone: TimeZone): String {
    return clock(at = Instant.fromEpochMilliseconds(this), timeZone = timeZone)
}

/**
 * The messages sent from the phone that the transcript's newest [page] does not hold yet. A sent one comes off once
 * a message of the user's with its text is there, from about when it was sent, or once the transcript has gone on
 * well past it — the text it holds may differ, a long one shortened. The Mac's clock and the phone's may differ.
 */
internal fun List<ChatOutgoing>.notShownIn(page: List<HistoryMessage>): List<ChatOutgoing> {
    val slack = ClockSlack.inWholeMilliseconds
    val newest = page.maxOfOrNull { message -> message.at } ?: Long.MIN_VALUE
    val arrived = page.filter { message -> message.role == HistoryRole.User }.toMutableList()
    return filter { outgoing ->
        if (outgoing.delivery != ChatDelivery.Sent) {
            return@filter true
        }
        val text = outgoing.text.normalized()
        // The computer writes a sent file's line after the words, so a message with files begins with them.
        val shown = arrived.firstOrNull { message ->
            val arrivedText = message.text.normalized()
            val isSame = if (outgoing.files.isEmpty()) {
                arrivedText == text
            } else {
                arrivedText.startsWith(text)
            }
            message.at >= outgoing.sentAt - slack && isSame
        }
        if (shown != null) {
            arrived.remove(shown)
            false
        } else {
            newest <= outgoing.sentAt + slack
        }
    }
}

/**
 * The newest page over what is shown: the messages before it stay, so the earlier pages loaded are kept. A page
 * that does not reach what is shown — more came than a page holds — replaces it.
 */
internal fun ImmutableList<ChatMessageItem>.withNewest(page: List<ChatMessageItem>): ImmutableList<ChatMessageItem> {
    val first = page.firstOrNull() ?: return this
    val at = indexOfFirst { message -> message.id == first.id }
    if (at < 0) {
        return page.toImmutableList()
    }
    return (subList(fromIndex = 0, toIndex = at) + page).toImmutableList()
}

internal fun SessionState?.toChatPhase(): ChatPhase {
    return when (this) {
        SessionState.Working, SessionState.Pending -> ChatPhase.Working
        SessionState.Asks, SessionState.Permission, SessionState.Stuck -> ChatPhase.Waiting
        SessionState.Idle, SessionState.Done -> ChatPhase.Idle
        SessionState.Failed -> ChatPhase.Failed
        null -> ChatPhase.Gone
    }
}

/** A message typed into the pane keeps its words, not always its spacing. */
private fun String.normalized(): String {
    return trim().replace(Whitespace, " ")
}

/** How far the Mac's clock and the phone's may be apart. */
private val ClockSlack = 2.minutes

private val Whitespace = Regex("""\s+""")

/** An outgoing message's id: never a transcript's, whose ids are uuids. */
private const val OUTGOING = "outgoing:"
