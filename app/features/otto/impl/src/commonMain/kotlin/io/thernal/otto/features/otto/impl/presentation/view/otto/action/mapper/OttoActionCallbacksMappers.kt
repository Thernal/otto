package io.thernal.otto.features.otto.impl.presentation.view.otto.action.mapper

import io.thernal.otto.features.otto.impl.presentation.view.otto.action.contract.OttoActionIntent
import io.thernal.otto.features.otto.impl.presentation.view.otto.components.OttoActionSheetCallbacks
import io.thernal.otto.features.otto.impl.presentation.view.otto.contract.OttoCallbacks
import io.thernal.otto.features.otto.impl.presentation.view.otto.contract.OttoIntent

/** Pairing again opens over the thread: the sheet closes first. */
internal fun ((OttoIntent) -> Unit).toOttoActionSheetCallbacks(callbacks: OttoCallbacks): OttoActionSheetCallbacks {
    return OttoActionSheetCallbacks(
        onClose = { this(OttoIntent.Action(OttoActionIntent.Close)) },
        onInput = { change ->
            this(OttoIntent.Action(OttoActionIntent.Input(inputId = change.inputId, value = change.value)))
        },
        onRun = { this(OttoIntent.Action(OttoActionIntent.Run)) },
        onDecline = { this(OttoIntent.Action(OttoActionIntent.Decline)) },
        onPairAgain = {
            this(OttoIntent.Action(OttoActionIntent.Close))
            callbacks.onPairAgain()
        },
    )
}
