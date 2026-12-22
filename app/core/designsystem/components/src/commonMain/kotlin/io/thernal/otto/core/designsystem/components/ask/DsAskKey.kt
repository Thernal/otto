package io.thernal.otto.core.designsystem.components.ask

import androidx.compose.runtime.Immutable

/**
 * One of an ask's two answers: its [label], what a press does, whether it is waiting for the Mac ([isBusy]), and
 * whether it can be pressed here at all ([isEnabled] — a card is run on the phone only).
 */
@Immutable
data class DsAskKey(
    val label: String,
    val onClick: () -> Unit,
    val isBusy: Boolean = false,
    val isEnabled: Boolean = true,
)
