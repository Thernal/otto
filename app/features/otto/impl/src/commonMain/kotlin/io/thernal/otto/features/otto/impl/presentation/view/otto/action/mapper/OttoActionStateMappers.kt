package io.thernal.otto.features.otto.impl.presentation.view.otto.action.mapper

import io.thernal.otto.core.presentation.api.compose.state.select
import io.thernal.otto.features.otto.impl.presentation.view.otto.components.OttoActionSheetState
import io.thernal.otto.features.otto.impl.presentation.view.otto.contract.OttoState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State

@Composable
internal fun State<OttoState>.toOttoActionSheetState(): State<OttoActionSheetState> {
    return select { screen ->
        val sheet = screen.actions.sheet
        OttoActionSheetState(card = sheet?.let { open -> screen.actions.cards[open.actionId] }, sheet = sheet)
    }
}
