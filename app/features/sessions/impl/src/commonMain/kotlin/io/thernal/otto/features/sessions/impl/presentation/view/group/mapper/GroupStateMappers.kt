package io.thernal.otto.features.sessions.impl.presentation.view.group.mapper

import io.thernal.otto.core.designsystem.components.ot.OtStateKind
import io.thernal.otto.features.asks.api.domain.model.Ask
import io.thernal.otto.features.asks.api.domain.model.AskKind
import io.thernal.otto.features.sessions.api.domain.model.LiveSession
import io.thernal.otto.features.sessions.api.domain.model.SessionState
import io.thernal.otto.features.sessions.api.domain.model.WaitingMark
import io.thernal.otto.features.sessions.api.domain.model.WaitingMarks
import io.thernal.otto.features.sessions.impl.presentation.view.group.model.GroupReply
import io.thernal.otto.features.sessions.impl.presentation.view.group.model.GroupTab
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList

/** The agents a computer runs in [project], by name; one that works for another is here only when it is [shown]. */
internal fun List<LiveSession>.inGroup(
    macId: String,
    project: String,
    shown: String?,
): List<LiveSession> {
    return filter { session -> session.macId == macId && session.projectId == project }
        .filter { session -> session.parentId == null || session.id == shown }
        .sortedWith(compareBy({ session -> session.toTitle().lowercase() }, { session -> session.id }))
}

internal fun LiveSession.toGroupTab(marks: WaitingMarks): GroupTab {
    return GroupTab(
        sessionId = id,
        title = toTitle(),
        state = toStateKind(marks = marks),
        isAtMenu = isAtMenu,
    )
}

/** What the action bar offers for [ask]: a permission's deny and allow, a question's choices; nothing for the rest. */
internal fun Ask?.toGroupAnswers(): ImmutableList<GroupReply> {
    return when (this?.kind) {
        AskKind.Permission -> persistentListOf(
            GroupReply.Permit(isAllowed = false),
            GroupReply.Permit(isAllowed = true),
        )

        AskKind.Choice -> options.map { option ->
            GroupReply.Choose(
                optionId = option.id,
                label = option.label,
            )
        }.toImmutableList()

        AskKind.Text, AskKind.Question, null -> persistentListOf()
    }
}

private fun LiveSession.toTitle(): String {
    return name ?: title?.lineSequence()?.firstOrNull()?.trim()?.takeIf { it.isNotBlank() } ?: project
}

/** Its state as its glyph; one that waits as the owner left it: put off, or finished and opened since. */
private fun LiveSession.toStateKind(marks: WaitingMarks): OtStateKind {
    val isWaiting = state !in setOf(SessionState.Working, SessionState.Pending, SessionState.Idle)
    return when {
        isWaiting && marks.has(mark = WaitingMark.Later, session = this) -> OtStateKind.Later

        state == SessionState.Done &&
            (
                marks.has(
                    mark = WaitingMark.Read,
                    session = this,
                ) || marks.has(mark = WaitingMark.Done, session = this)
                ) ->
            OtStateKind.Seen

        else -> state.toStateKind()
    }
}

/** An agent's state as its glyph: what waits on the owner orange, a failure red. */
internal fun SessionState.toStateKind(): OtStateKind {
    return when (this) {
        SessionState.Permission -> OtStateKind.Perm
        SessionState.Asks, SessionState.Stuck -> OtStateKind.Ask
        SessionState.Failed -> OtStateKind.Fail
        SessionState.Working -> OtStateKind.Work
        SessionState.Pending -> OtStateKind.Pending
        SessionState.Done -> OtStateKind.Done
        SessionState.Idle -> OtStateKind.Idle
    }
}
