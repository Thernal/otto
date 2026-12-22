package io.thernal.otto.features.otto.impl.presentation.view.otto.action.contract

sealed interface OttoActionIntent {
    data class Open(
        val id: String,
    ) : OttoActionIntent

    data object Close : OttoActionIntent

    data class Input(
        val inputId: String,
        val value: String,
    ) : OttoActionIntent

    /** Run was pressed in the sheet: the card is sent at once, with no prompt. */
    data object Run : OttoActionIntent

    data object Decline : OttoActionIntent
}
