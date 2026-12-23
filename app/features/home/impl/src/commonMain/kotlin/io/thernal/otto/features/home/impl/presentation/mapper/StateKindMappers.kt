package io.thernal.otto.features.home.impl.presentation.mapper

import io.thernal.otto.core.designsystem.components.ot.OtStateKind
import io.thernal.otto.features.sessions.api.domain.model.LiveSession
import io.thernal.otto.features.sessions.api.domain.model.SessionState
import io.thernal.otto.features.sessions.api.domain.model.WaitingMark
import io.thernal.otto.features.sessions.api.domain.model.WaitingMarks

/** Its state as its glyph; one that waits as the owner left it: put off, or finished and opened since. */
internal fun LiveSession.toStateKind(marks: WaitingMarks): OtStateKind {
    return when {
        isWaiting() && marks.has(mark = WaitingMark.Later, session = this) -> OtStateKind.Later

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
