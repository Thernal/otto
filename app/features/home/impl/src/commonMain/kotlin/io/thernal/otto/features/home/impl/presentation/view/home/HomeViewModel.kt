package io.thernal.otto.features.home.impl.presentation.view.home

import androidx.lifecycle.ViewModel
import io.thernal.otto.core.presentation.api.store.StoreFactory
import io.thernal.otto.core.presentation.api.store.StoreOwner
import io.thernal.otto.core.presentation.api.store.store
import io.thernal.otto.features.asks.api.domain.repository.AskSharedRepository
import io.thernal.otto.features.home.impl.presentation.view.home.contract.HomeIntent
import io.thernal.otto.features.home.impl.presentation.view.home.contract.HomeState
import io.thernal.otto.features.otto.api.domain.repository.OttoSharedRepository
import io.thernal.otto.features.people.api.domain.repository.PeopleSharedRepository
import io.thernal.otto.features.sessions.api.domain.repository.SessionSharedRepository
import io.thernal.otto.features.sessions.api.domain.repository.WaitingMarkRepository

class HomeViewModel(
    storeFactory: StoreFactory,
    askSharedRepository: AskSharedRepository,
    sessionSharedRepository: SessionSharedRepository,
    waitingMarkRepository: WaitingMarkRepository,
    ottoSharedRepository: OttoSharedRepository,
    peopleSharedRepository: PeopleSharedRepository,
) : ViewModel(),
    StoreOwner<HomeState, HomeIntent, Nothing> {
    override val store = store(
        factory = storeFactory,
        initialState = HomeState(),
        logic = HomeLogic(
            askSharedRepository = askSharedRepository,
            sessionSharedRepository = sessionSharedRepository,
            waitingMarkRepository = waitingMarkRepository,
            ottoSharedRepository = ottoSharedRepository,
            peopleSharedRepository = peopleSharedRepository,
        ),
    )
}
