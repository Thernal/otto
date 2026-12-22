package io.thernal.otto.features.home.impl.presentation.view.projects

import androidx.lifecycle.ViewModel
import io.thernal.otto.core.presentation.api.store.StoreFactory
import io.thernal.otto.core.presentation.api.store.StoreOwner
import io.thernal.otto.core.presentation.api.store.store
import io.thernal.otto.features.home.impl.domain.repository.HomeRepository
import io.thernal.otto.features.home.impl.presentation.view.projects.contract.ProjectsIntent
import io.thernal.otto.features.home.impl.presentation.view.projects.contract.ProjectsState
import io.thernal.otto.features.sessions.api.domain.repository.SessionSharedRepository

class ProjectsViewModel(
    storeFactory: StoreFactory,
    sessionSharedRepository: SessionSharedRepository,
    homeRepository: HomeRepository,
) : ViewModel(),
    StoreOwner<ProjectsState, ProjectsIntent, Nothing> {
    override val store = store(
        factory = storeFactory,
        initialState = ProjectsState(),
        logic = ProjectsLogic(
            sessionSharedRepository = sessionSharedRepository,
            homeRepository = homeRepository,
        ),
    )
}
