package io.thernal.otto.features.home.impl.presentation.view.waiting.model

import androidx.compose.runtime.Immutable
import io.thernal.otto.core.designsystem.components.ot.OtStateKind
import io.thernal.otto.features.home.impl.presentation.model.Ago

/** An agent that waits, by its [key]. [canBeDone]: it finished, so the owner can say done; what still asks cannot be. */
@Immutable
data class WaitingRow(
    val key: String,
    val macId: String,
    val sessionId: String,
    val path: String,
    val kind: OtStateKind,
    val title: String,
    val line: String,
    val ago: Ago,
    val canBeDone: Boolean,
) {
    val isLater: Boolean get() = kind == OtStateKind.Later
}
