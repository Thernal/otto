package io.thernal.otto.features.sessions.impl.presentation.view.group

import androidx.lifecycle.ViewModel
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactory
import io.thernal.otto.core.presentation.api.store.StoreFactory
import io.thernal.otto.core.presentation.api.store.StoreOwner
import io.thernal.otto.core.presentation.api.store.store
import io.thernal.otto.core.presentation.api.viewmodel.assisted.AssistedFactory
import io.thernal.otto.features.asks.api.domain.repository.AskSharedRepository
import io.thernal.otto.features.commands.api.domain.repository.CommandSharedRepository
import io.thernal.otto.features.sessions.api.presentation.navigation.GroupSharedRoute
import io.thernal.otto.features.sessions.impl.domain.repository.LastScreenRepository
import io.thernal.otto.features.sessions.impl.domain.repository.SessionRepository
import io.thernal.otto.features.sessions.impl.domain.repository.TerminalTextRepository
import io.thernal.otto.features.sessions.impl.presentation.view.group.contract.GroupEffect
import io.thernal.otto.features.sessions.impl.presentation.view.group.contract.GroupIntent
import io.thernal.otto.features.sessions.impl.presentation.view.group.contract.GroupState

class GroupViewModel(
    route: GroupSharedRoute,
    storeFactory: StoreFactory,
    sessionRepository: SessionRepository,
    askSharedRepository: AskSharedRepository,
    commandSharedRepository: CommandSharedRepository,
    terminalTextRepository: TerminalTextRepository,
    lastScreenRepository: LastScreenRepository,
) : ViewModel(),
    StoreOwner<GroupState, GroupIntent, GroupEffect> {
    override val store = store(
        factory = storeFactory,
        initialState = GroupState(title = route.title, selected = route.sessionId),
        logic = GroupLogic(
            macId = route.macId,
            path = route.path,
            first = route.sessionId,
            sessionRepository = sessionRepository,
            askSharedRepository = askSharedRepository,
            commandSharedRepository = commandSharedRepository,
            terminalTextRepository = terminalTextRepository,
            lastScreenRepository = lastScreenRepository,
        ),
    )

    fun interface Factory :
        AssistedFactory,
        ManualViewModelAssistedFactory {
        fun create(route: GroupSharedRoute): GroupViewModel
    }
}
