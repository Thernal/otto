package io.thernal.otto.features.people.wiring

import androidx.lifecycle.ViewModel
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.IntoMap
import dev.zacsweers.metro.Provides
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactory
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactoryKey
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import io.thernal.otto.core.presentation.api.store.StoreFactory
import io.thernal.otto.features.people.impl.domain.repository.PeopleRepository
import io.thernal.otto.features.people.impl.presentation.view.answer.AnswerViewModel
import io.thernal.otto.features.people.impl.presentation.view.invite.InviteViewModel
import io.thernal.otto.features.people.impl.presentation.view.join.JoinViewModel
import io.thernal.otto.features.people.impl.presentation.view.person.PersonViewModel
import io.thernal.otto.features.sessions.api.domain.repository.SessionSharedRepository

@BindingContainer
@ContributesTo(AppScope::class)
interface PeopleViewModelsModule {
    companion object {
        @Provides
        @IntoMap
        @ManualViewModelAssistedFactoryKey(AnswerViewModel.Factory::class)
        fun provideAnswerViewModelFactory(
            storeFactory: StoreFactory,
            peopleRepository: PeopleRepository,
        ): ManualViewModelAssistedFactory {
            return AnswerViewModel.Factory { route ->
                AnswerViewModel(
                    route = route,
                    storeFactory = storeFactory,
                    peopleRepository = peopleRepository,
                )
            }
        }

        @Provides
        @IntoMap
        @ManualViewModelAssistedFactoryKey(PersonViewModel.Factory::class)
        fun providePersonViewModelFactory(
            storeFactory: StoreFactory,
            peopleRepository: PeopleRepository,
        ): ManualViewModelAssistedFactory {
            return PersonViewModel.Factory { route ->
                PersonViewModel(
                    route = route,
                    storeFactory = storeFactory,
                    peopleRepository = peopleRepository,
                )
            }
        }

        @Provides
        @IntoMap
        @ManualViewModelAssistedFactoryKey(JoinViewModel.Factory::class)
        fun provideJoinViewModelFactory(
            storeFactory: StoreFactory,
            peopleRepository: PeopleRepository,
            sessionSharedRepository: SessionSharedRepository,
        ): ManualViewModelAssistedFactory {
            return JoinViewModel.Factory { route ->
                JoinViewModel(
                    route = route,
                    storeFactory = storeFactory,
                    peopleRepository = peopleRepository,
                    sessionSharedRepository = sessionSharedRepository,
                )
            }
        }

        @Provides
        @IntoMap
        @ViewModelKey(InviteViewModel::class)
        fun provideInviteViewModel(
            storeFactory: StoreFactory,
            peopleRepository: PeopleRepository,
            sessionSharedRepository: SessionSharedRepository,
        ): ViewModel {
            return InviteViewModel(
                storeFactory = storeFactory,
                peopleRepository = peopleRepository,
                sessionSharedRepository = sessionSharedRepository,
            )
        }
    }
}
