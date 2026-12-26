package io.thernal.otto.features.people.impl.presentation.view.person

import androidx.lifecycle.ViewModel
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactory
import io.thernal.otto.core.presentation.api.store.StoreFactory
import io.thernal.otto.core.presentation.api.store.StoreOwner
import io.thernal.otto.core.presentation.api.store.store
import io.thernal.otto.core.presentation.api.viewmodel.assisted.AssistedFactory
import io.thernal.otto.features.people.api.presentation.navigation.PeopleSharedRoute
import io.thernal.otto.features.people.impl.domain.repository.PeopleRepository
import io.thernal.otto.features.people.impl.presentation.view.person.contract.PersonEffect
import io.thernal.otto.features.people.impl.presentation.view.person.contract.PersonIntent
import io.thernal.otto.features.people.impl.presentation.view.person.contract.PersonState

class PersonViewModel(
    route: PeopleSharedRoute.OfPerson,
    storeFactory: StoreFactory,
    peopleRepository: PeopleRepository,
) : ViewModel(),
    StoreOwner<PersonState, PersonIntent, PersonEffect> {
    override val store = store(
        factory = storeFactory,
        initialState = PersonState(),
        logic = PersonLogic(
            personId = route.personId,
            peopleRepository = peopleRepository,
        ),
    )

    fun interface Factory :
        AssistedFactory,
        ManualViewModelAssistedFactory {
        fun create(route: PeopleSharedRoute.OfPerson): PersonViewModel
    }
}
