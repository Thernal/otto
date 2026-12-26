package io.thernal.otto.features.people.impl.presentation.view.person.contract

import androidx.compose.runtime.Immutable
import io.thernal.otto.features.people.api.domain.model.Person
import io.thernal.otto.features.people.impl.presentation.view.person.model.AskedItem
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/**
 * The [person] as their computer has them now, absent once removed, and what they [asked], the latest first.
 * [isRemoving] while the owner is asked about it, [isSending] while an answer is on its way: the keys rest.
 */
@Immutable
data class PersonState(
    val isLoaded: Boolean = false,
    val person: Person? = null,
    val asked: ImmutableList<AskedItem> = persistentListOf(),
    val isRemoving: Boolean = false,
    val isSending: Boolean = false,
)
