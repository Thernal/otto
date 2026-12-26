package io.thernal.otto.features.people.impl.presentation.view.person.model

import androidx.compose.runtime.Immutable
import io.thernal.otto.features.people.api.domain.model.PersonRequestState

/** A past request of a person; [at] is its time of day, or the day it was on. */
@Immutable
data class AskedItem(
    val id: String,
    val command: String,
    val state: PersonRequestState,
    val error: String?,
    val at: String,
)
