package io.thernal.otto.features.otto.impl.presentation.view.otto

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.features.otto.impl.presentation.view.otto.components.OttoManagersSheet
import io.thernal.otto.features.otto.impl.presentation.view.otto.components.OttoWindow
import io.thernal.otto.features.otto.impl.presentation.view.otto.contract.OttoCallbacks
import io.thernal.otto.features.otto.impl.presentation.view.otto.contract.OttoIntent
import io.thernal.otto.features.otto.impl.presentation.view.otto.contract.OttoState
import io.thernal.otto.features.otto.impl.presentation.view.otto.mapper.toOttoChatBarCallbacks
import io.thernal.otto.features.otto.impl.presentation.view.otto.mapper.toOttoChatBarState
import io.thernal.otto.features.otto.impl.presentation.view.otto.mapper.toOttoManagersSheetCallbacks
import io.thernal.otto.features.otto.impl.presentation.view.otto.mapper.toOttoManagersSheetState
import io.thernal.otto.features.otto.impl.presentation.view.otto.mapper.toOttoPlace
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoPlace

/** [hasBack] while the page is not the app's first screen. */
@Composable
internal fun OttoContent(
    state: State<OttoState>,
    hasBack: Boolean,
    onIntent: (OttoIntent) -> Unit,
    callbacks: OttoCallbacks,
    modifier: Modifier = Modifier,
) {
    OttoManagersSheet(
        state = state.toOttoManagersSheetState(),
        callbacks = onIntent.toOttoManagersSheetCallbacks(),
    )
    OttoWindow(
        place = state.toOttoPlace().value,
        bar = state.toOttoChatBarState(hasBack = hasBack),
        callbacks = onIntent.toOttoChatBarCallbacks(callbacks = callbacks),
        modifier = modifier,
    )
}

@DsPreview
@Composable
private fun Preview() {
    OttoContent(
        state = rememberUpdatedState(OttoState(place = OttoPlace.Nowhere)),
        hasBack = false,
        onIntent = {},
        callbacks = OttoCallbacks(onBack = {}, onFiles = {}),
    )
}
