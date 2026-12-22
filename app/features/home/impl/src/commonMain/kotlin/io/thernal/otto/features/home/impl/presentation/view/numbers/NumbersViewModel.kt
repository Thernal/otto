package io.thernal.otto.features.home.impl.presentation.view.numbers

import androidx.lifecycle.ViewModel
import io.thernal.otto.core.presentation.api.store.StoreFactory
import io.thernal.otto.core.presentation.api.store.StoreOwner
import io.thernal.otto.core.presentation.api.store.store
import io.thernal.otto.features.home.impl.presentation.view.numbers.contract.NumbersState
import io.thernal.otto.features.sessions.api.domain.repository.SessionSharedRepository

class NumbersViewModel(
    storeFactory: StoreFactory,
    sessionSharedRepository: SessionSharedRepository,
) : ViewModel(),
    StoreOwner<NumbersState, Nothing, Nothing> {
    override val store = store(
        factory = storeFactory,
        initialState = NumbersState(),
        logic = NumbersLogic(sessionSharedRepository = sessionSharedRepository),
    )
}
