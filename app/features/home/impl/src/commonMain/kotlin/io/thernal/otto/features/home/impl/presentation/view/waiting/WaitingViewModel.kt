package io.thernal.otto.features.home.impl.presentation.view.waiting

import androidx.lifecycle.ViewModel
import io.thernal.otto.core.presentation.api.store.StoreFactory
import io.thernal.otto.core.presentation.api.store.StoreOwner
import io.thernal.otto.core.presentation.api.store.store
import io.thernal.otto.features.asks.api.domain.repository.AskSharedRepository
import io.thernal.otto.features.home.impl.presentation.view.waiting.contract.WaitingIntent
import io.thernal.otto.features.home.impl.presentation.view.waiting.contract.WaitingState
import io.thernal.otto.features.sessions.api.domain.repository.FinishedSeenRepository
import io.thernal.otto.features.sessions.api.domain.repository.SessionSharedRepository

class WaitingViewModel(
    storeFactory: StoreFactory,
    askSharedRepository: AskSharedRepository,
    sessionSharedRepository: SessionSharedRepository,
    finishedSeenRepository: FinishedSeenRepository,
) : ViewModel(),
    StoreOwner<WaitingState, WaitingIntent, Nothing> {
    override val store = store(
        factory = storeFactory,
        initialState = WaitingState(),
        logic = WaitingLogic(
            askSharedRepository = askSharedRepository,
            sessionSharedRepository = sessionSharedRepository,
            finishedSeenRepository = finishedSeenRepository,
        ),
    )
}
