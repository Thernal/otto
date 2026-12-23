package io.thernal.otto.features.otto.impl.presentation.view.otto.model

import androidx.compose.runtime.Immutable

/** What Otto's page shows. */
@Immutable
sealed interface OttoPlace {
    /** Where Otto runs is not known yet. */
    data object Unknown : OttoPlace

    /** Otto runs with no window of its own to show, or nowhere. */
    data object Nowhere : OttoPlace

    /** Otto's own window on the computer [macId], as `otto chat` shows it there; no [sessionId] while none runs in it. */
    data class Terminal(
        val macId: String,
        val sessionId: String?,
    ) : OttoPlace
}
