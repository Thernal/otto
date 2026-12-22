package io.thernal.otto.features.otto.impl.presentation.view.otto.components

import io.thernal.otto.features.otto.impl.presentation.view.otto.action.model.OttoActionBlockItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.action.model.OttoActionOutcomeItem
import otto.features.otto.impl.generated.resources.Res
import otto.features.otto.impl.generated.resources.otto_action_blocked_changed
import otto.features.otto.impl.generated.resources.otto_action_blocked_closed
import otto.features.otto.impl.generated.resources.otto_action_blocked_digest
import otto.features.otto.impl.generated.resources.otto_action_blocked_expired
import otto.features.otto.impl.generated.resources.otto_action_blocked_invalid
import otto.features.otto.impl.generated.resources.otto_action_blocked_no_lock
import otto.features.otto.impl.generated.resources.otto_action_blocked_unverified
import otto.features.otto.impl.generated.resources.otto_action_outcome_not_sent
import otto.features.otto.impl.generated.resources.otto_action_outcome_refused
import otto.features.otto.impl.generated.resources.otto_action_outcome_taken
import otto.features.otto.impl.generated.resources.otto_action_outcome_unanswered
import androidx.compose.runtime.Composable
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** What became of Run or Decline, in words: taken, refused with the Mac's reason, or stopped on the phone. */
@Composable
internal fun OttoActionOutcomeItem.label(): String {
    return when (this) {
        OttoActionOutcomeItem.Taken -> stringResource(Res.string.otto_action_outcome_taken)
        is OttoActionOutcomeItem.Refused -> stringResource(Res.string.otto_action_outcome_refused, error)
        is OttoActionOutcomeItem.Blocked -> stringResource(reason.label())
        OttoActionOutcomeItem.Unanswered -> stringResource(Res.string.otto_action_outcome_unanswered)
        OttoActionOutcomeItem.NotSent -> stringResource(Res.string.otto_action_outcome_not_sent)
    }
}

private fun OttoActionBlockItem.label(): StringResource {
    return when (this) {
        OttoActionBlockItem.Closed -> Res.string.otto_action_blocked_closed
        OttoActionBlockItem.Expired -> Res.string.otto_action_blocked_expired
        OttoActionBlockItem.Unverified -> Res.string.otto_action_blocked_unverified
        OttoActionBlockItem.DigestMismatch -> Res.string.otto_action_blocked_digest
        OttoActionBlockItem.InvalidInput -> Res.string.otto_action_blocked_invalid
        OttoActionBlockItem.Changed -> Res.string.otto_action_blocked_changed
        OttoActionBlockItem.NoScreenLock -> Res.string.otto_action_blocked_no_lock
    }
}
