package io.thernal.otto.features.otto.impl.presentation.view.otto.action.model

import androidx.compose.runtime.Immutable
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.ImmutableSet

/**
 * The open sheet of the card [actionId]; [digest] is the card's as it was when the sheet opened, so a card that
 * changed since is not run. [values] are the inputs given, [invalid] those not as the card asks.
 */
@Immutable
data class OttoActionSheetItem(
    val actionId: String,
    val digest: String,
    val values: ImmutableMap<String, String>,
    val invalid: ImmutableSet<String>,
    val isSending: Boolean,
    val outcome: OttoActionOutcomeItem?,
)
