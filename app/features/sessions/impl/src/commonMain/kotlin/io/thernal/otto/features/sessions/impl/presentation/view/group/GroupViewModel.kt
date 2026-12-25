package io.thernal.otto.features.sessions.impl.presentation.view.group

import androidx.lifecycle.ViewModel
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactory
import io.thernal.otto.core.presentation.api.store.StoreFactory
import io.thernal.otto.core.presentation.api.store.StoreOwner
import io.thernal.otto.core.presentation.api.store.store
import io.thernal.otto.core.presentation.api.viewmodel.assisted.AssistedFactory
import io.thernal.otto.features.asks.api.domain.repository.AskSharedRepository
import io.thernal.otto.features.commands.api.domain.repository.CommandSharedRepository
import io.thernal.otto.features.otto.api.domain.repository.OttoSharedRepository
import io.thernal.otto.features.sessions.api.domain.repository.WaitingMarkRepository
import io.thernal.otto.features.sessions.impl.domain.repository.LastScreenRepository
import io.thernal.otto.features.sessions.impl.domain.repository.SessionNotesRepository
import io.thernal.otto.features.sessions.impl.domain.repository.SessionRepository
import io.thernal.otto.features.sessions.impl.domain.repository.TerminalTextRepository
import io.thernal.otto.features.sessions.impl.presentation.view.group.contract.GroupEffect
import io.thernal.otto.features.sessions.impl.presentation.view.group.contract.GroupIntent
import io.thernal.otto.features.sessions.impl.presentation.view.group.contract.GroupState
import io.thernal.otto.features.sessions.impl.presentation.view.group.model.GroupPlace

@Suppress("LongParameterList") // What the terminal's page takes, each repository its own.
class GroupViewModel(
    place: GroupPlace,
    storeFactory: StoreFactory,
    sessionRepository: SessionRepository,
    askSharedRepository: AskSharedRepository,
    commandSharedRepository: CommandSharedRepository,
    waitingMarkRepository: WaitingMarkRepository,
    terminalTextRepository: TerminalTextRepository,
    lastScreenRepository: LastScreenRepository,
    sessionNotesRepository: SessionNotesRepository,
    ottoSharedRepository: OttoSharedRepository,
) : ViewModel(),
    StoreOwner<GroupState, GroupIntent, GroupEffect> {
    override val store = store(
        factory = storeFactory,
        initialState = GroupState(title = place.title, selected = place.sessionId),
        logic = GroupLogic(
            place = place,
            sessionRepository = sessionRepository,
            askSharedRepository = askSharedRepository,
            commandSharedRepository = commandSharedRepository,
            waitingMarkRepository = waitingMarkRepository,
            terminalTextRepository = terminalTextRepository,
            lastScreenRepository = lastScreenRepository,
            sessionNotesRepository = sessionNotesRepository,
            ottoSharedRepository = ottoSharedRepository,
        ),
    )

    fun interface Factory :
        AssistedFactory,
        ManualViewModelAssistedFactory {
        fun create(place: GroupPlace): GroupViewModel
    }
}
