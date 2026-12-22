package io.thernal.otto.features.home.impl.presentation.view.waiting.model

import androidx.compose.runtime.Immutable
import io.thernal.otto.core.designsystem.components.ot.OtEmphasis

/** An answer key on an ask's card: how it stands out, and what it sends (which names it). */
@Immutable
data class WaitingAnswer(
    val emphasis: OtEmphasis,
    val reply: WaitingReply,
)
