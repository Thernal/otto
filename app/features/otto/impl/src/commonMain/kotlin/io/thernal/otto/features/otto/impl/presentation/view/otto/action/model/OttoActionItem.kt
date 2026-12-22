package io.thernal.otto.features.otto.impl.presentation.view.otto.action.model

import androidx.compose.runtime.Immutable
import kotlinx.collections.immutable.ImmutableList

/**
 * A card as the owner reads it. [minutesLeft] counts for an open one. [isDigestMatching] is whether the phone's own
 * digest of what is shown is the Mac's; one that is not cannot be run. [trust]: whether the card checked as its Mac's,
 * signed with the keys [kid] names. [isRunAvailable]: this phone can run cards (iOS signs none yet);
 * [isScreenLockSet]: it has the secure lock screen running one needs.
 */
@Immutable
data class OttoActionItem(
    val id: String,
    val taskId: String?,
    val title: String,
    val mac: String,
    val purpose: String,
    val phase: OttoActionPhase,
    val minutesLeft: Int,
    val run: OttoActionRunItem,
    val inputs: ImmutableList<OttoActionInputItem>,
    val isDigestMatching: Boolean,
    val trust: OttoActionTrustItem,
    val kid: String?,
    val isRunAvailable: Boolean,
    val isScreenLockSet: Boolean,
    val exitCode: Int?,
    val output: String?,
    val error: String?,
)
