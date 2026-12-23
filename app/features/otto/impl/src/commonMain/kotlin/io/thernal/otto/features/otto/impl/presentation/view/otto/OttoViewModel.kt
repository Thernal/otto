package io.thernal.otto.features.otto.impl.presentation.view.otto

import androidx.lifecycle.ViewModel
import io.thernal.otto.core.presentation.api.store.StoreFactory
import io.thernal.otto.core.presentation.api.store.StoreOwner
import io.thernal.otto.core.presentation.api.store.store
import io.thernal.otto.features.otto.impl.domain.repository.OttoRepository
import io.thernal.otto.features.otto.impl.presentation.view.otto.contract.OttoEffect
import io.thernal.otto.features.otto.impl.presentation.view.otto.contract.OttoIntent
import io.thernal.otto.features.otto.impl.presentation.view.otto.contract.OttoState
import io.thernal.otto.features.sessions.api.domain.repository.SessionSharedRepository

class OttoViewModel(
    storeFactory: StoreFactory,
    ottoRepository: OttoRepository,
    sessionSharedRepository: SessionSharedRepository,
) : ViewModel(),
    StoreOwner<OttoState, OttoIntent, OttoEffect> {
    override val store = store(
        factory = storeFactory,
        initialState = OttoState(),
        logic = OttoLogic(ottoRepository = ottoRepository, sessionSharedRepository = sessionSharedRepository),
    )
}
