package io.thernal.otto.features.otto.impl.presentation.view.otto.mapper

import io.thernal.otto.features.otto.impl.domain.model.OttoAssistant
import io.thernal.otto.features.otto.impl.domain.model.OttoAssistantState
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoPhase
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoPlace
import org.jetbrains.compose.resources.StringResource
import otto.features.otto.impl.generated.resources.Res
import otto.features.otto.impl.generated.resources.otto_phase_idle
import otto.features.otto.impl.generated.resources.otto_phase_offline
import otto.features.otto.impl.generated.resources.otto_phase_starting
import otto.features.otto.impl.generated.resources.otto_phase_stopped
import otto.features.otto.impl.generated.resources.otto_phase_waiting
import otto.features.otto.impl.generated.resources.otto_phase_working

internal fun OttoPhase.label(): StringResource {
    return when (this) {
        OttoPhase.Offline -> Res.string.otto_phase_offline
        OttoPhase.Starting -> Res.string.otto_phase_starting
        OttoPhase.Idle -> Res.string.otto_phase_idle
        OttoPhase.Working -> Res.string.otto_phase_working
        OttoPhase.Waiting -> Res.string.otto_phase_waiting
        OttoPhase.Stopped -> Res.string.otto_phase_stopped
    }
}

internal fun OttoAssistant?.toOttoPhase(): OttoPhase {
    return when (this?.state) {
        null -> OttoPhase.Offline
        OttoAssistantState.Starting -> OttoPhase.Starting
        OttoAssistantState.Idle -> OttoPhase.Idle
        OttoAssistantState.Working -> OttoPhase.Working
        OttoAssistantState.Waiting -> OttoPhase.Waiting
        OttoAssistantState.Stopped -> OttoPhase.Stopped
    }
}

internal fun OttoAssistant.toOttoPlace(): OttoPlace {
    return if (hasWindow) {
        OttoPlace.Terminal(macId = macId, sessionId = sessionId)
    } else {
        OttoPlace.Nowhere
    }
}
