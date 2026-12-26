package io.thernal.otto.features.people.impl.presentation.view.person.contract

import io.thernal.otto.features.people.api.domain.model.Person

sealed interface PersonIntent {
    /** The number is the one on their screen too. */
    data object SameCode : PersonIntent

    /** The owner was checked: [person] comes in, by the number that was shown. */
    data class Confirmed(val person: Person) : PersonIntent

    data object OtherCode : PersonIntent

    data class Stop(val command: String) : PersonIntent

    data object AskRemove : PersonIntent

    data object CancelRemove : PersonIntent

    data object ConfirmRemove : PersonIntent
}
