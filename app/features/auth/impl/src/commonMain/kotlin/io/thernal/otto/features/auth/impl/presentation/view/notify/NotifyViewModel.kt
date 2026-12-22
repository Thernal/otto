package io.thernal.otto.features.auth.impl.presentation.view.notify

import io.thernal.otto.features.auth.impl.domain.repository.AuthRepository
import io.thernal.otto.features.auth.impl.presentation.view.notify.contract.NotifyIntent
import androidx.lifecycle.ViewModel
import io.thernal.otto.core.presentation.api.store.StoreFactory
import io.thernal.otto.core.presentation.api.store.StoreOwner
import io.thernal.otto.core.presentation.api.store.store

class NotifyViewModel(
    storeFactory: StoreFactory,
    authRepository: AuthRepository,
) : ViewModel(),
    StoreOwner<Unit, NotifyIntent, Nothing> {
    override val store = store(
        factory = storeFactory,
        initialState = Unit,
        logic = NotifyLogic(authRepository = authRepository),
    )
}
