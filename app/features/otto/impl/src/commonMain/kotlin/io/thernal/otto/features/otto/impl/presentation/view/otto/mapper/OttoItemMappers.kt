package io.thernal.otto.features.otto.impl.presentation.view.otto.mapper

import io.thernal.otto.core.designsystem.foundation.format.clock
import io.thernal.otto.core.protocol.ChatEvent
import io.thernal.otto.features.otto.impl.domain.model.OttoAssistant
import io.thernal.otto.features.otto.impl.domain.model.OttoAssistantState
import io.thernal.otto.features.otto.impl.domain.model.OttoDelivery
import io.thernal.otto.features.otto.impl.domain.model.OttoMessage
import io.thernal.otto.features.otto.impl.domain.model.OttoRole
import io.thernal.otto.features.otto.impl.presentation.view.otto.file.mapper.toOttoFileItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoMessageDelivery
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoMessageItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoMessageKind
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoPhase
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoPlace
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoSearchItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoStatus
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/**
 * A line of the daemon's is read ([ChatEvent]): a worker's report or last message is the worker's line, the report in
 * its parts;
 * a moment a short line of its own, without the daemon's worker head.
 */
internal fun OttoMessage.toOttoMessageItem(
    timeZone: TimeZone,
    today: Long,
): OttoMessageItem {
    val event = if (role == OttoRole.Event) {
        ChatEvent.of(text = text)
    } else {
        null
    }
    val kind = when (role) {
        OttoRole.Assistant -> OttoMessageKind.Otto

        OttoRole.Owner -> OttoMessageKind.Owner

        OttoRole.Event -> if (event is ChatEvent.Report || event is ChatEvent.LastMessage) {
            OttoMessageKind.Worker
        } else {
            OttoMessageKind.Event
        }
    }
    return OttoMessageItem(
        id = id,
        kind = kind,
        text = when (event) {
            is ChatEvent.Report -> event.toPlainText()
            is ChatEvent.LastMessage -> event.text
            is ChatEvent.Moment -> event.text
            ChatEvent.Noise, null -> text
        },
        report = (event as? ChatEvent.Report)?.toOttoReportItem(),
        time = createdAt.toOttoTime(timeZone = timeZone, today = today),
        source = source?.takeIf { place -> place != PHONE },
        delivery = when (delivery) {
            OttoDelivery.Delivered -> null
            OttoDelivery.Sending -> OttoMessageDelivery.Sending
            OttoDelivery.Failed -> OttoMessageDelivery.Failed
        },
        actionId = actionId,
        file = file?.toOttoFileItem(),
        replyTaskId = aboutTask,
        say = say?.toOttoSayItem(),
    )
}

/** [query]'s first place in the message, with a little of what is around it. */
internal fun OttoMessage.toOttoSearchItem(
    query: String,
    timeZone: TimeZone,
    today: Long,
): OttoSearchItem {
    val item = toOttoMessageItem(timeZone = timeZone, today = today)
    val flat = item.text.replace(oldValue = "\n", newValue = " ")
    val at = flat.indexOf(string = query, ignoreCase = true).coerceAtLeast(minimumValue = 0)
    val start = (at - SNIPPET_BEFORE).coerceAtLeast(minimumValue = 0)
    val snippet = flat.substring(startIndex = start).take(n = SNIPPET_LENGTH)
    return OttoSearchItem(
        id = item.id,
        kind = item.kind,
        text = if (start > 0) {
            ELLIPSIS + snippet
        } else {
            snippet
        },
        time = item.time,
    )
}

/** The time of day; the date before it for a message not of [today] (an epoch day). */
internal fun Long.toOttoTime(
    timeZone: TimeZone,
    today: Long,
): String {
    val instant = Instant.fromEpochMilliseconds(this)
    val at = instant.toLocalDateTime(timeZone)
    val time = clock(at = instant, timeZone = timeZone)
    if (at.date.toEpochDays() == today) {
        return time
    }
    return at.day.twoDigits() + DATE_SEPARATOR + at.month.ordinal.plus(1).twoDigits() + " " + time
}

/** The newest message, when it is Otto's yes-or-no question, is offered its two answers. */
internal fun List<OttoMessageItem>.withReplies(): List<OttoMessageItem> {
    val newest = lastOrNull() ?: return this
    if (newest.kind != OttoMessageKind.Otto || !newest.text.isYesNoQuestion()) {
        return this
    }
    return dropLast(1) + newest.copy(isYesNo = true)
}

/**
 * A question answered by yes or no: the text's last sentence asks, and asks no "what", "which", "how"… nor "this or
 * that" — in English or in Azerbaijani, the languages the owner and Otto speak.
 */
internal fun String.isYesNoQuestion(): Boolean {
    val text = trim().trimEnd('*', '_', ' ')
    if (!text.endsWith('?')) {
        return false
    }
    val start = text.dropLast(1).indexOfLast { char -> char in SentenceEnds } + 1
    val words = text.substring(start).lowercase().split(WordBreak).filter { word -> word.isNotEmpty() }
    return words.isNotEmpty() && words.size <= QUESTION_WORDS_MAX && words.none { word -> word in OpenWords }
}

/** Marks Otto's run of messages: the first of each carries the name, the rest go on under it. */
internal fun List<OttoMessageItem>.named(): List<OttoMessageItem> {
    return mapIndexed { at, message ->
        val previous = getOrNull(at - 1)
        message.copy(isNamed = message.kind != OttoMessageKind.Otto || previous?.kind != OttoMessageKind.Otto)
    }
}

internal fun OttoAssistant?.toOttoStatus(): OttoStatus {
    if (this == null) {
        return OttoStatus(phase = OttoPhase.Offline, context = null, lastLine = null)
    }
    return OttoStatus(
        phase = when (state) {
            OttoAssistantState.Starting -> OttoPhase.Starting
            OttoAssistantState.Idle -> OttoPhase.Idle
            OttoAssistantState.Working -> OttoPhase.Working
            OttoAssistantState.Waiting -> OttoPhase.Waiting
            OttoAssistantState.Stopped -> OttoPhase.Stopped
        },
        context = context,
        lastLine = lastLine.takeIf { state == OttoAssistantState.Working },
        isTyping = isTyping,
    )
}

internal fun OttoAssistant?.toOttoPlace(): OttoPlace {
    return if (this?.hasWindow == true) {
        OttoPlace.Terminal(macId = macId, sessionId = sessionId)
    } else {
        OttoPlace.Chat
    }
}

private fun Int.twoDigits(): String {
    return toString().padStart(length = 2, padChar = '0')
}

private const val PHONE = "phone"
private const val DATE_SEPARATOR = "."

private const val SNIPPET_BEFORE = 40
private const val SNIPPET_LENGTH = 160
private const val ELLIPSIS = "…"

private const val QUESTION_WORDS_MAX = 40
private val SentenceEnds = setOf('.', '!', '?', '\n')
private val WordBreak = Regex("[^\\p{L}']+")
private val OpenWords = setOf(
    "what", "which", "where", "when", "why", "how", "who", "whom", "whose", "or",
    "nə", "nəyi", "nəyə", "nədən", "nədir", "hansı", "hansını", "hara", "harada", "haraya", "haradan", "niyə",
    "necə", "neçə", "kim", "kimə", "yoxsa", "ya",
)
