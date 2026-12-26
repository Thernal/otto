package io.thernal.otto.features.people.impl.presentation.view.answer

import androidx.lifecycle.ViewModel
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactory
import io.thernal.otto.core.presentation.api.store.StoreFactory
import io.thernal.otto.core.presentation.api.store.StoreOwner
import io.thernal.otto.core.presentation.api.store.store
import io.thernal.otto.core.presentation.api.viewmodel.assisted.AssistedFactory
import io.thernal.otto.features.people.api.presentation.navigation.PeopleSharedRoute
import io.thernal.otto.features.people.impl.domain.repository.PeopleRepository
import io.thernal.otto.features.people.impl.presentation.view.answer.contract.AnswerEffect
import io.thernal.otto.features.people.impl.presentation.view.answer.contract.AnswerIntent
import io.thernal.otto.features.people.impl.presentation.view.answer.contract.AnswerState

class AnswerViewModel(
    route: PeopleSharedRoute.Request,
    storeFactory: StoreFactory,
    peopleRepository: PeopleRepository,
) : ViewModel(),
    StoreOwner<AnswerState, AnswerIntent, AnswerEffect> {
    override val store = store(
        factory = storeFactory,
        initialState = AnswerState(),
        logic = AnswerLogic(
            requestId = route.requestId,
            peopleRepository = peopleRepository,
        ),
    )

    fun interface Factory :
        AssistedFactory,
        ManualViewModelAssistedFactory {
        fun create(route: PeopleSharedRoute.Request): AnswerViewModel
    }
}
