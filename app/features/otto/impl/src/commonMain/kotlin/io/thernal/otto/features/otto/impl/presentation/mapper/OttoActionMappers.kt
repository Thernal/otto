package io.thernal.otto.features.otto.impl.presentation.mapper

import io.thernal.otto.features.otto.impl.domain.model.OttoAction
import io.thernal.otto.features.otto.impl.domain.model.OttoActionState
import io.thernal.otto.features.otto.impl.domain.model.stateAt

/** The cards that still wait for the owner at [now]: open, and not out of time. */
internal fun List<OttoAction>.openAt(now: Long): List<OttoAction> {
    return filter { action -> action.stateAt(now) == OttoActionState.Open }
}
