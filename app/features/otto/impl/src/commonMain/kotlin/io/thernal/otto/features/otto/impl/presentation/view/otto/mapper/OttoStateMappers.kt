package io.thernal.otto.features.otto.impl.presentation.view.otto.mapper

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import io.thernal.otto.core.presentation.api.compose.state.select
import io.thernal.otto.features.otto.impl.presentation.view.otto.components.OttoChatBarState
import io.thernal.otto.features.otto.impl.presentation.view.otto.components.OttoManagersSheetState
import io.thernal.otto.features.otto.impl.presentation.view.otto.contract.OttoState
import io.thernal.otto.features.otto.impl.presentation.view.otto.mapper.toOttoChatBarState
import io.thernal.otto.features.otto.impl.presentation.view.otto.mapper.toOttoManagersSheetState
import io.thernal.otto.features.otto.impl.presentation.view.otto.mapper.toOttoPlace
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoPlace

@Composable
internal fun State<OttoState>.toOttoChatBarState(hasBack: Boolean): State<OttoChatBarState> {
    return select { screen ->
        OttoChatBarState(
            phase = screen.phase,
            mac = screen.mac,
            hasBack = hasBack,
            canChoose = screen.managers.size > 1,
            others = screen.managers.filterNot { manager -> manager.isCurrent }.sumOf { manager -> manager.waiting },
        )
    }
}

@Composable
internal fun State<OttoState>.toOttoPlace(): State<OttoPlace> {
    return select { screen -> screen.place }
}

@Composable
internal fun State<OttoState>.toOttoManagersSheetState(): State<OttoManagersSheetState> {
    return select { screen ->
        OttoManagersSheetState(isVisible = screen.isChoosingManager, managers = screen.managers)
    }
}
