package io.thernal.otto.features.home.impl.presentation.view.waiting.model

import androidx.compose.runtime.Immutable
import io.thernal.otto.features.home.impl.presentation.model.Ago
import io.thernal.otto.features.people.api.domain.model.PersonRequestState

/** What a person's agent asks: its [command] and who sent it; the rest is on its page. */
@Immutable
data class WaitingRequest(
    val id: String,
    val command: String,
    val person: String,
    val state: PersonRequestState,
    val ago: Ago,
)
