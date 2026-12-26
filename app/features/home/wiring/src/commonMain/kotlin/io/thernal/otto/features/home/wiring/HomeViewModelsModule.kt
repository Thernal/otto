package io.thernal.otto.features.home.wiring

import androidx.lifecycle.ViewModel
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.IntoMap
import dev.zacsweers.metro.Provides
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import io.thernal.otto.core.presentation.api.store.StoreFactory
import io.thernal.otto.features.asks.api.domain.repository.AskSharedRepository
import io.thernal.otto.features.home.impl.domain.repository.HomeRepository
import io.thernal.otto.features.home.impl.domain.repository.NameRepository
import io.thernal.otto.features.home.impl.presentation.view.home.HomeViewModel
import io.thernal.otto.features.home.impl.presentation.view.numbers.NumbersViewModel
import io.thernal.otto.features.home.impl.presentation.view.projects.ProjectsViewModel
import io.thernal.otto.features.home.impl.presentation.view.waiting.WaitingViewModel
import io.thernal.otto.features.otto.api.domain.repository.OttoSharedRepository
import io.thernal.otto.features.people.api.domain.repository.PeopleSharedRepository
import io.thernal.otto.features.sessions.api.domain.repository.SessionSharedRepository
import io.thernal.otto.features.sessions.api.domain.repository.WaitingMarkRepository

@BindingContainer
@ContributesTo(AppScope::class)
interface HomeViewModelsModule {
    companion object {
        @Provides
        @IntoMap
        @ViewModelKey(HomeViewModel::class)
        fun provideHomeViewModel(
            storeFactory: StoreFactory,
            askSharedRepository: AskSharedRepository,
            sessionSharedRepository: SessionSharedRepository,
            waitingMarkRepository: WaitingMarkRepository,
            ottoSharedRepository: OttoSharedRepository,
            peopleSharedRepository: PeopleSharedRepository,
        ): ViewModel {
            return HomeViewModel(
                storeFactory = storeFactory,
                askSharedRepository = askSharedRepository,
                sessionSharedRepository = sessionSharedRepository,
                waitingMarkRepository = waitingMarkRepository,
                ottoSharedRepository = ottoSharedRepository,
                peopleSharedRepository = peopleSharedRepository,
            )
        }

        @Provides
        @IntoMap
        @ViewModelKey(ProjectsViewModel::class)
        fun provideProjectsViewModel(
            storeFactory: StoreFactory,
            sessionSharedRepository: SessionSharedRepository,
            waitingMarkRepository: WaitingMarkRepository,
            homeRepository: HomeRepository,
            nameRepository: NameRepository,
        ): ViewModel {
            return ProjectsViewModel(
                storeFactory = storeFactory,
                sessionSharedRepository = sessionSharedRepository,
                waitingMarkRepository = waitingMarkRepository,
                homeRepository = homeRepository,
                nameRepository = nameRepository,
            )
        }

        @Provides
        @IntoMap
        @ViewModelKey(WaitingViewModel::class)
        fun provideWaitingViewModel(
            storeFactory: StoreFactory,
            askSharedRepository: AskSharedRepository,
            sessionSharedRepository: SessionSharedRepository,
            waitingMarkRepository: WaitingMarkRepository,
            ottoSharedRepository: OttoSharedRepository,
            peopleSharedRepository: PeopleSharedRepository,
            nameRepository: NameRepository,
        ): ViewModel {
            return WaitingViewModel(
                storeFactory = storeFactory,
                askSharedRepository = askSharedRepository,
                sessionSharedRepository = sessionSharedRepository,
                waitingMarkRepository = waitingMarkRepository,
                ottoSharedRepository = ottoSharedRepository,
                peopleSharedRepository = peopleSharedRepository,
                nameRepository = nameRepository,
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
