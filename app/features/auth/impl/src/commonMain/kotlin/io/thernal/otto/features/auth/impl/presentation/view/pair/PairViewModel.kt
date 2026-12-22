package io.thernal.otto.features.auth.impl.presentation.view.pair

import io.thernal.otto.features.auth.impl.domain.repository.AuthRepository
import io.thernal.otto.features.auth.impl.presentation.view.pair.contract.PairEffect
import io.thernal.otto.features.auth.impl.presentation.view.pair.contract.PairIntent
import io.thernal.otto.features.auth.impl.presentation.view.pair.contract.PairState
import androidx.lifecycle.ViewModel
import io.thernal.otto.core.presentation.api.store.StoreFactory
import io.thernal.otto.core.presentation.api.store.StoreOwner
import io.thernal.otto.core.presentation.api.store.store

class PairViewModel(
    storeFactory: StoreFactory,
    authRepository: AuthRepository,
) : ViewModel(),
    StoreOwner<PairState, PairIntent, PairEffect> {
    override val store = store(
        factory = storeFactory,
        initialState = PairState(),
        logic = PairLogic(authRepository = authRepository),
    )
}
