package io.thernal.otto.features.home.impl.presentation.view.home

import androidx.lifecycle.ViewModel
import io.thernal.otto.core.presentation.api.store.StoreFactory
import io.thernal.otto.core.presentation.api.store.StoreOwner
import io.thernal.otto.core.presentation.api.store.store
import io.thernal.otto.features.home.impl.domain.repository.HomeRepository
import io.thernal.otto.features.home.impl.presentation.view.home.contract.HomeIntent
import io.thernal.otto.features.home.impl.presentation.view.home.contract.HomeState
import io.thernal.otto.features.asks.api.domain.repository.AskSharedRepository
import io.thernal.otto.features.sessions.api.domain.repository.FinishedSeenRepository
import io.thernal.otto.features.sessions.api.domain.repository.SessionSharedRepository

class HomeViewModel(
    storeFactory: StoreFactory,
    homeRepository: HomeRepository,
    askSharedRepository: AskSharedRepository,
    sessionSharedRepository: SessionSharedRepository,
    finishedSeenRepository: FinishedSeenRepository,
) : ViewModel(),
    StoreOwner<HomeState, HomeIntent, Nothing> {
    override val store = store(
        factory = storeFactory,
        initialState = HomeState(),
        logic = HomeLogic(
            homeRepository = homeRepository,
            askSharedRepository = askSharedRepository,
            sessionSharedRepository = sessionSharedRepository,
            finishedSeenRepository = finishedSeenRepository,
        ),
    )
}
