package io.thernal.otto.features.otto.impl.presentation.view.otto.mapper

import io.thernal.otto.core.protocol.ChatEvent
import io.thernal.otto.features.otto.impl.domain.model.OttoMessage
import io.thernal.otto.features.otto.impl.domain.model.OttoRole
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoMessageKind
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoMessageItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoReportItem
import kotlinx.collections.immutable.toImmutableList

/** A worker's turn that ended with nothing to say: no chat shows it. */
internal fun OttoMessage.isNoise(): Boolean {
    return role == OttoRole.Event && ChatEvent.of(text = text) == ChatEvent.Noise
}

/**
 * What the main chat shows: the owner's and Otto's words, the action cards and the daemon's own lines; a worker's
 * report and a task's moments stay in the task's thread.
 */
internal fun OttoMessageItem.isInMainChat(taskId: String?): Boolean {
    return when (kind) {
        OttoMessageKind.Owner, OttoMessageKind.Otto -> true
        OttoMessageKind.Worker -> false
        OttoMessageKind.Event -> actionId != null || taskId == null
    }
}

/** A report's parts as one plain text, for search and for a screen reader. */
internal fun ChatEvent.Report.toPlainText(): String {
    return (listOfNotNull(state, question) + changed + listOfNotNull(verified)).joinToString(separator = "\n")
}

internal fun ChatEvent.Report.toOttoReportItem(): OttoReportItem {
    return OttoReportItem(state = state, question = question, changed = changed.toImmutableList(), verified = verified)
}
