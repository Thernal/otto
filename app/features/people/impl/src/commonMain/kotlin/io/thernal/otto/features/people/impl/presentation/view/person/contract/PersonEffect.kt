package io.thernal.otto.features.people.impl.presentation.view.person.contract

import io.thernal.otto.core.presentation.api.string.UiString
import io.thernal.otto.features.people.api.domain.model.Person

sealed interface PersonEffect {
    data class Message(val text: UiString) : PersonEffect

    /** Letting somebody in asks the phone's owner first; then the view sends `Confirmed`. */
    data class Check(val person: Person) : PersonEffect

    data object Gone : PersonEffect
}
