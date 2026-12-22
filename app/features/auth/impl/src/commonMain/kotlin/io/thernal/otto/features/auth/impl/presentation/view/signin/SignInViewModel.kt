package io.thernal.otto.features.auth.impl.presentation.view.signin

import io.thernal.otto.features.auth.impl.domain.repository.AuthRepository
import io.thernal.otto.features.auth.impl.presentation.view.signin.contract.SignInEffect
import io.thernal.otto.features.auth.impl.presentation.view.signin.contract.SignInIntent
import io.thernal.otto.features.auth.impl.presentation.view.signin.contract.SignInState
import androidx.lifecycle.ViewModel
import io.thernal.otto.core.presentation.api.store.StoreFactory
import io.thernal.otto.core.presentation.api.store.StoreOwner
import io.thernal.otto.core.presentation.api.store.store

class SignInViewModel(
    storeFactory: StoreFactory,
    authRepository: AuthRepository,
) : ViewModel(),
    StoreOwner<SignInState, SignInIntent, SignInEffect> {
    override val store = store(
        factory = storeFactory,
        initialState = SignInState(),
        logic = SignInLogic(authRepository = authRepository),
    )
}
