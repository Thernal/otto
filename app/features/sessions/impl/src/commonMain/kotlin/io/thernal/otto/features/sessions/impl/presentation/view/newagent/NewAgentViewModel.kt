package io.thernal.otto.features.sessions.impl.presentation.view.newagent

import androidx.lifecycle.ViewModel
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactory
import io.thernal.otto.core.presentation.api.store.StoreFactory
import io.thernal.otto.core.presentation.api.store.StoreOwner
import io.thernal.otto.core.presentation.api.store.store
import io.thernal.otto.core.presentation.api.viewmodel.assisted.AssistedFactory
import io.thernal.otto.features.sessions.api.presentation.navigation.NewAgentSharedRoute
import io.thernal.otto.features.sessions.impl.domain.repository.DraftRepository
import io.thernal.otto.features.sessions.impl.domain.repository.PermissionModeRepository
import io.thernal.otto.features.sessions.impl.domain.repository.SessionRepository
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.contract.NewAgentEffect
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.contract.NewAgentIntent
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.contract.NewAgentState
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.mapper.toNewAgentState

class NewAgentViewModel(
    route: NewAgentSharedRoute,
    storeFactory: StoreFactory,
    sessionRepository: SessionRepository,
    permissionModeRepository: PermissionModeRepository,
    draftRepository: DraftRepository,
) : ViewModel(),
    StoreOwner<NewAgentState, NewAgentIntent, NewAgentEffect> {
    override val store = store(
        factory = storeFactory,
        initialState = route.toNewAgentState(),
        logic = NewAgentLogic(
            path = route.path,
            sessionRepository = sessionRepository,
            permissionModeRepository = permissionModeRepository,
            draftRepository = draftRepository,
        ),
    )

    fun interface Factory :
        AssistedFactory,
        ManualViewModelAssistedFactory {
        fun create(route: NewAgentSharedRoute): NewAgentViewModel
    }
}
