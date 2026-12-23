package io.thernal.otto.features.home.impl.presentation.view.waiting.model

import androidx.compose.runtime.Immutable
import io.thernal.otto.core.designsystem.components.ot.OtStateKind
import kotlinx.collections.immutable.ImmutableList

/** An ask's card, of the agent [key]: who asks and where, the question, the command it would run, the answers. */
@Immutable
data class WaitingAsk(
    val id: String,
    val key: String,
    val macId: String,
    val sessionId: String,
    val kind: OtStateKind,
    val title: String,
    val where: String,
    val ask: String,
    val code: String?,
    val answers: ImmutableList<WaitingAnswer>,
)
