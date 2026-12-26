package io.thernal.otto.features.people.impl.presentation.navigation

import androidx.navigation3.runtime.EntryProviderScope
import io.thernal.otto.core.navigation.api.presentation.host.navEntry
import io.thernal.otto.core.navigation.api.presentation.model.Route
import io.thernal.otto.core.navigation.api.presentation.navigator.NavigationGraphProvider
import io.thernal.otto.features.people.api.presentation.navigation.PeopleSharedRoute
import io.thernal.otto.features.people.impl.domain.model.Invite
import io.thernal.otto.features.people.impl.presentation.view.answer.AnswerView
import io.thernal.otto.features.people.impl.presentation.view.invite.InviteView
import io.thernal.otto.features.people.impl.presentation.view.join.JoinView
import io.thernal.otto.features.people.impl.presentation.view.person.PersonView

class PeopleGraphProvider : NavigationGraphProvider {
    override fun EntryProviderScope<Route>.provide() {
        navEntry<PeopleSharedRoute.Invite> { InviteView() }
        navEntry<PeopleSharedRoute.OfPerson> { route -> PersonView(route = route) }
        navEntry<PeopleSharedRoute.Request> { route -> AnswerView(route = route) }
        navEntry<PeopleSharedRoute.Join> { route -> JoinView(route = route) }
    }
}
