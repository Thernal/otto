package io.thernal.otto.features.people.api.presentation.navigation

import androidx.compose.runtime.Immutable
import io.thernal.otto.core.navigation.api.presentation.model.Route

@Immutable
sealed interface PeopleSharedRoute : Route {
    /** Invites a person: the link they join with, then the number to compare. */
    data object Invite : PeopleSharedRoute

    /** A person: asking to join, or in. */
    data class OfPerson(val personId: String) : PeopleSharedRoute

    data class Request(val requestId: String) : PeopleSharedRoute

    /** Another person's invitation, scanned here for the owner's own computer: [link] is its `otto://join?…`. */
    data class Join(val link: String) : PeopleSharedRoute
}
