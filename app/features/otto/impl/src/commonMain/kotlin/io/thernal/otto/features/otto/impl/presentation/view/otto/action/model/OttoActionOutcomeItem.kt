package io.thernal.otto.features.otto.impl.presentation.view.otto.action.model

import androidx.compose.runtime.Immutable

/** What became of Run or Decline: [Taken] by the Mac, [Refused] with its reason, [Blocked] on the phone. */
@Immutable
sealed interface OttoActionOutcomeItem {
    data object Taken : OttoActionOutcomeItem

    data class Refused(
        val error: String,
    ) : OttoActionOutcomeItem

    data class Blocked(
        val reason: OttoActionBlockItem,
    ) : OttoActionOutcomeItem

    data object Unanswered : OttoActionOutcomeItem

    data object NotSent : OttoActionOutcomeItem
}
