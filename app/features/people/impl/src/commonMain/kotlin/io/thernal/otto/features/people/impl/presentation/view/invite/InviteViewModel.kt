package io.thernal.otto.features.people.impl.presentation.view.invite

import androidx.lifecycle.ViewModel
import io.thernal.otto.core.presentation.api.store.StoreFactory
import io.thernal.otto.core.presentation.api.store.StoreOwner
import io.thernal.otto.core.presentation.api.store.store
import io.thernal.otto.features.people.impl.domain.repository.PeopleRepository
import io.thernal.otto.features.people.impl.presentation.view.invite.contract.InviteEffect
import io.thernal.otto.features.people.impl.presentation.view.invite.contract.InviteIntent
import io.thernal.otto.features.people.impl.presentation.view.invite.contract.InviteState
import io.thernal.otto.features.sessions.api.domain.repository.SessionSharedRepository

class InviteViewModel(
    storeFactory: StoreFactory,
    peopleRepository: PeopleRepository,
    sessionSharedRepository: SessionSharedRepository,
) : ViewModel(),
    StoreOwner<InviteState, InviteIntent, InviteEffect> {
    override val store = store(
        factory = storeFactory,
        initialState = InviteState(),
        logic = InviteLogic(
            peopleRepository = peopleRepository,
            sessionSharedRepository = sessionSharedRepository,
        ),
    )
}
