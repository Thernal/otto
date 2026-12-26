package io.thernal.otto.features.people.impl.presentation.view.join

import androidx.lifecycle.ViewModel
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactory
import io.thernal.otto.core.presentation.api.store.StoreFactory
import io.thernal.otto.core.presentation.api.store.StoreOwner
import io.thernal.otto.core.presentation.api.store.store
import io.thernal.otto.core.presentation.api.viewmodel.assisted.AssistedFactory
import io.thernal.otto.features.people.api.presentation.navigation.PeopleSharedRoute
import io.thernal.otto.features.people.impl.domain.repository.PeopleRepository
import io.thernal.otto.features.people.impl.presentation.view.join.contract.JoinEffect
import io.thernal.otto.features.people.impl.presentation.view.join.contract.JoinIntent
import io.thernal.otto.features.people.impl.presentation.view.join.contract.JoinState
import io.thernal.otto.features.sessions.api.domain.repository.SessionSharedRepository

class JoinViewModel(
    route: PeopleSharedRoute.Join,
    storeFactory: StoreFactory,
    peopleRepository: PeopleRepository,
    sessionSharedRepository: SessionSharedRepository,
) : ViewModel(),
    StoreOwner<JoinState, JoinIntent, JoinEffect> {
    override val store = store(
        factory = storeFactory,
        initialState = JoinState(),
        logic = JoinLogic(
            link = route.link,
            peopleRepository = peopleRepository,
            sessionSharedRepository = sessionSharedRepository,
        ),
    )

    fun interface Factory :
        AssistedFactory,
        ManualViewModelAssistedFactory {
        fun create(route: PeopleSharedRoute.Join): JoinViewModel
    }
}
