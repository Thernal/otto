package io.thernal.otto.features.sessions.impl.presentation.view.closed

import androidx.lifecycle.ViewModel
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactory
import io.thernal.otto.core.presentation.api.store.StoreFactory
import io.thernal.otto.core.presentation.api.store.StoreOwner
import io.thernal.otto.core.presentation.api.store.store
import io.thernal.otto.core.presentation.api.viewmodel.assisted.AssistedFactory
import io.thernal.otto.features.sessions.api.domain.model.ArchivedAgent
import io.thernal.otto.features.sessions.impl.domain.repository.SessionRepository
import io.thernal.otto.features.sessions.impl.presentation.view.closed.contract.ClosedChatIntent
import io.thernal.otto.features.sessions.impl.presentation.view.closed.contract.ClosedChatState
import io.thernal.otto.features.sessions.impl.presentation.view.closed.mapper.toClosedChatHead
import kotlin.time.Clock
import kotlinx.datetime.TimeZone

class ClosedChatViewModel(
    agent: ArchivedAgent,
    storeFactory: StoreFactory,
    sessionRepository: SessionRepository,
) : ViewModel(),
    StoreOwner<ClosedChatState, ClosedChatIntent, Nothing> {
    override val store = store(
        factory = storeFactory,
        initialState = ClosedChatState(
            head = agent.toClosedChatHead(now = Clock.System.now(), timeZone = TimeZone.currentSystemDefault()),
        ),
        logic = ClosedChatLogic(agent = agent, sessionRepository = sessionRepository),
    )

    fun interface Factory :
        AssistedFactory,
        ManualViewModelAssistedFactory {
        fun create(agent: ArchivedAgent): ClosedChatViewModel
    }
}
