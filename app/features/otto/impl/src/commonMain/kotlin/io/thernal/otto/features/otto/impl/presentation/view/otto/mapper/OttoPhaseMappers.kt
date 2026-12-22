package io.thernal.otto.features.otto.impl.presentation.view.otto.mapper

import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoPhase
import otto.features.otto.impl.generated.resources.Res
import otto.features.otto.impl.generated.resources.otto_phase_idle
import otto.features.otto.impl.generated.resources.otto_phase_offline
import otto.features.otto.impl.generated.resources.otto_phase_starting
import otto.features.otto.impl.generated.resources.otto_phase_stopped
import otto.features.otto.impl.generated.resources.otto_phase_waiting
import otto.features.otto.impl.generated.resources.otto_phase_working
import io.thernal.otto.core.designsystem.components.state.DsState
import org.jetbrains.compose.resources.StringResource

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

internal fun OttoPhase.toDsState(): DsState {
    return when (this) {
        OttoPhase.Offline -> DsState.Offline
        OttoPhase.Starting -> DsState.Queued
        OttoPhase.Idle -> DsState.Idle
        OttoPhase.Working -> DsState.Working
        OttoPhase.Waiting -> DsState.Needs
        OttoPhase.Stopped -> DsState.Stopped
    }
}
