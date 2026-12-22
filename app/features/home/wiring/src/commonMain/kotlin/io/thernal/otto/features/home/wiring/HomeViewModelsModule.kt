package io.thernal.otto.features.home.wiring

import androidx.lifecycle.ViewModel
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.IntoMap
import dev.zacsweers.metro.Provides
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import io.thernal.otto.core.presentation.api.store.StoreFactory
import io.thernal.otto.features.home.impl.domain.repository.HomeRepository
import io.thernal.otto.features.asks.api.domain.repository.AskSharedRepository
import io.thernal.otto.features.home.impl.presentation.view.home.HomeViewModel
import io.thernal.otto.features.home.impl.presentation.view.numbers.NumbersViewModel
import io.thernal.otto.features.home.impl.presentation.view.projects.ProjectsViewModel
import io.thernal.otto.features.home.impl.presentation.view.waiting.WaitingViewModel
import io.thernal.otto.features.sessions.api.domain.repository.FinishedSeenRepository
import io.thernal.otto.features.sessions.api.domain.repository.SessionSharedRepository

@BindingContainer
@ContributesTo(AppScope::class)
interface HomeViewModelsModule {
    companion object {
        @Provides
        @IntoMap
        @ViewModelKey(HomeViewModel::class)
        fun provideHomeViewModel(
            storeFactory: StoreFactory,
            homeRepository: HomeRepository,
            askSharedRepository: AskSharedRepository,
            sessionSharedRepository: SessionSharedRepository,
            finishedSeenRepository: FinishedSeenRepository,
        ): ViewModel {
            return HomeViewModel(
                storeFactory = storeFactory,
                homeRepository = homeRepository,
                askSharedRepository = askSharedRepository,
                sessionSharedRepository = sessionSharedRepository,
                finishedSeenRepository = finishedSeenRepository,
            )
        }

        @Provides
        @IntoMap
        @ViewModelKey(ProjectsViewModel::class)
        fun provideProjectsViewModel(
            storeFactory: StoreFactory,
            sessionSharedRepository: SessionSharedRepository,
            homeRepository: HomeRepository,
        ): ViewModel {
            return ProjectsViewModel(
                storeFactory = storeFactory,
                sessionSharedRepository = sessionSharedRepository,
                homeRepository = homeRepository,
            )
        }

        @Provides
        @IntoMap
        @ViewModelKey(WaitingViewModel::class)
        fun provideWaitingViewModel(
            storeFactory: StoreFactory,
            askSharedRepository: AskSharedRepository,
            sessionSharedRepository: SessionSharedRepository,
            finishedSeenRepository: FinishedSeenRepository,
        ): ViewModel {
            return WaitingViewModel(
                storeFactory = storeFactory,
                askSharedRepository = askSharedRepository,
                sessionSharedRepository = sessionSharedRepository,
                finishedSeenRepository = finishedSeenRepository,
            )
        }

        @Provides
        @IntoMap
        @ViewModelKey(NumbersViewModel::class)
        fun provideNumbersViewModel(
            storeFactory: StoreFactory,
            sessionSharedRepository: SessionSharedRepository,
        ): ViewModel {
            return NumbersViewModel(storeFactory = storeFactory, sessionSharedRepository = sessionSharedRepository)
        }
    }
}
