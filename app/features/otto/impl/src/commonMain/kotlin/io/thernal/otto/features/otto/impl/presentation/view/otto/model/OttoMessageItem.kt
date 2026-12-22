package io.thernal.otto.features.otto.impl.presentation.view.otto.model

import androidx.compose.runtime.Immutable
import io.thernal.otto.features.otto.impl.presentation.view.otto.file.model.OttoFileItem

/**
 * [delivery] only for the phone's own messages not taken yet; [actionId], the action card the message stands for.
 * [isNamed]: the first of a run of Otto's, which
 * carries Otto's name for the run; [isYesNo]: Otto's newest, a question answered by yes or no — offered as two keys.
 * [report]: a worker's report, the parts of a [OttoMessageKind.Worker] line. [file]: the file Otto hands the owner, which
 * the message shows as a card.
 * [reply]: the message an owner's message answers, quoted at its top; [replyTaskId]: the task a reply to this message
 * belongs to. [say]: the message as a title with its description, drawn instead of [text].
 */
@Immutable
data class OttoMessageItem(
    val id: String,
    val kind: OttoMessageKind,
    val text: String,
    val time: String,
    val source: String?,
    val delivery: OttoMessageDelivery?,
    val actionId: String? = null,
    val isNamed: Boolean = true,
    val isYesNo: Boolean = false,
    val report: OttoReportItem? = null,
    val file: OttoFileItem? = null,
    val reply: OttoQuoteItem? = null,
    val replyTaskId: String? = null,
    val say: OttoSayItem? = null,
)
