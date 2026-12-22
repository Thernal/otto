package io.thernal.otto.features.auth.wiring

import io.thernal.otto.features.auth.impl.domain.repository.AuthRepository
import io.thernal.otto.features.auth.impl.presentation.view.notify.NotifyViewModel
import io.thernal.otto.features.auth.impl.presentation.view.pair.PairViewModel
import io.thernal.otto.features.auth.impl.presentation.view.signin.SignInViewModel
import androidx.lifecycle.ViewModel
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.IntoMap
import dev.zacsweers.metro.Provides
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import io.thernal.otto.core.presentation.api.store.StoreFactory

@BindingContainer
@ContributesTo(AppScope::class)
interface AuthViewModelsModule {
    companion object {
        @Provides
        @IntoMap
        @ViewModelKey(SignInViewModel::class)
        fun provideSignInViewModel(
            storeFactory: StoreFactory,
            authRepository: AuthRepository,
        ): ViewModel {
            return SignInViewModel(storeFactory = storeFactory, authRepository = authRepository)
        }

        @Provides
        @IntoMap
        @ViewModelKey(PairViewModel::class)
        fun providePairViewModel(
            storeFactory: StoreFactory,
            authRepository: AuthRepository,
        ): ViewModel {
            return PairViewModel(storeFactory = storeFactory, authRepository = authRepository)
        }

        @Provides
        @IntoMap
        @ViewModelKey(NotifyViewModel::class)
        fun provideNotifyViewModel(
            storeFactory: StoreFactory,
            authRepository: AuthRepository,
        ): ViewModel {
            return NotifyViewModel(storeFactory = storeFactory, authRepository = authRepository)
        }
    }
}
