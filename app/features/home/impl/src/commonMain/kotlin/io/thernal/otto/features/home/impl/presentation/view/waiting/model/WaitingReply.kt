package io.thernal.otto.features.home.impl.presentation.view.waiting.model

import androidx.compose.runtime.Immutable

/** What an answer key sends: a permission's allow or deny, one of a question's choices, or the agent opened. */
@Immutable
sealed interface WaitingReply {
    data class Permit(
        val isAllowed: Boolean,
    ) : WaitingReply

    data class Choose(
        val optionId: String,
        val label: String,
    ) : WaitingReply

    data object Open : WaitingReply
}
