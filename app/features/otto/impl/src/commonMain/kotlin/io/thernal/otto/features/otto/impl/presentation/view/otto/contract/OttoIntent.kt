package io.thernal.otto.features.otto.impl.presentation.view.otto.contract

import io.thernal.otto.features.otto.impl.presentation.view.otto.contract.OttoIntent

sealed interface OttoIntent {
    /** Stops Otto's turn. */
    data object Interrupt : OttoIntent

    /** Otto starts over with an empty context. */
    data object Renew : OttoIntent

    data object OpenManagers : OttoIntent

    data object CloseManagers : OttoIntent

    /** The page is [macId]'s Otto's from now on. */
    data class ChooseManager(
        val macId: String,
    ) : OttoIntent
}
