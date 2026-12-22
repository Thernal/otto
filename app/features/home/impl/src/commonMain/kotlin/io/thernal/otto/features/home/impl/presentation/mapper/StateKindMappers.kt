package io.thernal.otto.features.home.impl.presentation.mapper

import io.thernal.otto.core.designsystem.components.ot.OtStateKind
import io.thernal.otto.features.sessions.api.domain.model.SessionState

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
