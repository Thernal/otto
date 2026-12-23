package io.thernal.otto.features.otto.impl.presentation.view.otto.mapper

import io.thernal.otto.features.otto.impl.presentation.view.otto.components.OttoChatBarCallbacks
import io.thernal.otto.features.otto.impl.presentation.view.otto.components.OttoManagersSheetCallbacks
import io.thernal.otto.features.otto.impl.presentation.view.otto.components.OttoMenuCallbacks
import io.thernal.otto.features.otto.impl.presentation.view.otto.contract.OttoCallbacks
import io.thernal.otto.features.otto.impl.presentation.view.otto.contract.OttoIntent
import io.thernal.otto.features.otto.impl.presentation.view.otto.mapper.toOttoChatBarCallbacks
import io.thernal.otto.features.otto.impl.presentation.view.otto.mapper.toOttoManagersSheetCallbacks

internal fun ((OttoIntent) -> Unit).toOttoChatBarCallbacks(callbacks: OttoCallbacks): OttoChatBarCallbacks {
    return OttoChatBarCallbacks(
        onBack = callbacks.onBack,
        onRenew = { this(OttoIntent.Renew) },
        menu = OttoMenuCallbacks(
            onFiles = callbacks.onFiles,
            onStop = { this(OttoIntent.Interrupt) },
        ),
        onChoose = { this(OttoIntent.OpenManagers) },
    )
}

internal fun ((OttoIntent) -> Unit).toOttoManagersSheetCallbacks(): OttoManagersSheetCallbacks {
    return OttoManagersSheetCallbacks(
        onChoose = { macId -> this(OttoIntent.ChooseManager(macId = macId)) },
        onClose = { this(OttoIntent.CloseManagers) },
    )
}
