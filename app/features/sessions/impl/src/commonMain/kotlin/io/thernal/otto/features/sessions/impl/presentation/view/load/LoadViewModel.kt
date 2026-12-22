package io.thernal.otto.features.sessions.impl.presentation.view.load

import androidx.lifecycle.ViewModel
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactory
import io.thernal.otto.core.presentation.api.store.StoreFactory
import io.thernal.otto.core.presentation.api.store.StoreOwner
import io.thernal.otto.core.presentation.api.store.store
import io.thernal.otto.core.presentation.api.viewmodel.assisted.AssistedFactory
import io.thernal.otto.features.sessions.api.presentation.navigation.LoadSharedRoute
import io.thernal.otto.features.sessions.impl.domain.repository.SessionRepository
import io.thernal.otto.features.sessions.impl.presentation.view.load.contract.LoadIntent
import io.thernal.otto.features.sessions.impl.presentation.view.load.contract.LoadState

class LoadViewModel(
    route: LoadSharedRoute,
    storeFactory: StoreFactory,
    sessionRepository: SessionRepository,
) : ViewModel(),
    StoreOwner<LoadState, LoadIntent, Nothing> {
    override val store = store(
        factory = storeFactory,
        initialState = LoadState(chosen = route.macId),
        logic = LoadLogic(macId = route.macId, sessionRepository = sessionRepository),
    )

    fun interface Factory :
        AssistedFactory,
        ManualViewModelAssistedFactory {
        fun create(route: LoadSharedRoute): LoadViewModel
    }
}
