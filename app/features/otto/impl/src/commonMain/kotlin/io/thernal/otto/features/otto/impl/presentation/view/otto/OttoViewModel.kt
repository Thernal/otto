package io.thernal.otto.features.otto.impl.presentation.view.otto

import androidx.lifecycle.ViewModel
import io.thernal.otto.core.navigation.api.presentation.deeplink.DeepLinkIngress
import io.thernal.otto.core.presentation.api.store.StoreFactory
import io.thernal.otto.core.presentation.api.store.StoreOwner
import io.thernal.otto.core.presentation.api.store.store
import io.thernal.otto.features.otto.impl.domain.repository.OttoFileRepository
import io.thernal.otto.features.otto.impl.domain.repository.OttoRepository
import io.thernal.otto.features.otto.impl.presentation.view.otto.contract.OttoEffect
import io.thernal.otto.features.otto.impl.presentation.view.otto.contract.OttoIntent
import io.thernal.otto.features.otto.impl.presentation.view.otto.contract.OttoState
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoPlace
import io.thernal.otto.features.sessions.api.domain.repository.SessionSharedRepository
import io.thernal.otto.features.sessions.api.domain.repository.SpeechSharedRepository

class OttoViewModel(
    storeFactory: StoreFactory,
    ottoRepository: OttoRepository,
    ottoFileRepository: OttoFileRepository,
    sessionSharedRepository: SessionSharedRepository,
    speechSharedRepository: SpeechSharedRepository,
    deepLinkIngress: DeepLinkIngress,
) : ViewModel(),
    StoreOwner<OttoState, OttoIntent, OttoEffect> {
    override val store = store(
        factory = storeFactory,
        initialState = OttoState(place = OttoPlace.Unknown),
        logic = OttoLogic(
            ottoRepository = ottoRepository,
            ottoFileRepository = ottoFileRepository,
            sessionSharedRepository = sessionSharedRepository,
            speechSharedRepository = speechSharedRepository,
            deepLinkIngress = deepLinkIngress,
        ),
    )
}
