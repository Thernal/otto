package io.thernal.otto.desktop.desk

import io.thernal.otto.core.daemon.ChatRole
import io.thernal.otto.core.designsystem.foundation.format.clock
import io.thernal.otto.core.protocol.ChatAttachment
import io.thernal.otto.core.protocol.ChatEvent
import io.thernal.otto.desktop.Row
import kotlin.time.Instant
import kotlinx.datetime.TimeZone

/**
 * The chat's rows as lines, oldest first. A line of the daemon's is read ([ChatEvent]): a moment is a line of its
 * own; a worker's report or last message, and a turn that ended with nothing to say, are no line at all.
 * Each task that is still [waiting] has its latest line of Otto's that asks yes or no offered the two answers,
 * whatever has been said since.
 */
fun List<Row>.toMessages(
    waiting: Set<String>,
    timeZone: TimeZone,
): List<DeskMessage> {
    val lines = mapNotNull { row ->
        val (kind, text) = when (row.role) {
            ChatRole.Owner -> DeskMessageKind.Owner to row.text
            ChatRole.Assistant -> DeskMessageKind.Otto to row.text
            ChatRole.Event -> when (val event = ChatEvent.of(row.text)) {
                is ChatEvent.Moment -> DeskMessageKind.Event to event.text
                is ChatEvent.Report, is ChatEvent.LastMessage, ChatEvent.Noise -> return@mapNotNull null
            }
        }
        val (words, files) = if (kind == DeskMessageKind.Owner) ChatAttachment.split(text) else text to emptyList()
        DeskMessage(
            id = row.id,
            kind = kind,
            text = words,
            attachments = files,
            file = row.file,
            time = clock(Instant.fromEpochMilliseconds(row.at), timeZone),
            taskId = row.taskId,
            replyTo = row.replyTo,
        )
    }
    val asking = waiting.mapNotNull { taskId ->
        lines.lastOrNull { line -> line.kind == DeskMessageKind.Otto && line.taskId == taskId && line.text.isYesNoQuestion() }?.id
    }.toSet()
    return lines.map { line -> if (line.id in asking) line.copy(isYesNo = true) else line }
}

/**
 * Otto's chat: what the owner and Otto said in it, and the daemon's lines of no task; the workers' lines are left out.
 */
internal fun List<DeskMessage>.forOtto(): List<DeskMessage> = filter {
    it.kind == DeskMessageKind.Owner || it.kind == DeskMessageKind.Otto || (it.kind == DeskMessageKind.Event && it.taskId == null)
}
