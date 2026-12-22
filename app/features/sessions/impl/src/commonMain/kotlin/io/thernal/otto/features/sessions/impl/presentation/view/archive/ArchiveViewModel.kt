package io.thernal.otto.features.sessions.impl.presentation.view.archive

import androidx.lifecycle.ViewModel
import io.thernal.otto.core.presentation.api.store.StoreFactory
import io.thernal.otto.core.presentation.api.store.StoreOwner
import io.thernal.otto.core.presentation.api.store.store
import io.thernal.otto.features.sessions.impl.domain.repository.SessionRepository
import io.thernal.otto.features.sessions.impl.presentation.view.archive.contract.ArchiveIntent
import io.thernal.otto.features.sessions.impl.presentation.view.archive.contract.ArchiveState

class ArchiveViewModel(
    storeFactory: StoreFactory,
    sessionRepository: SessionRepository,
) : ViewModel(),
    StoreOwner<ArchiveState, ArchiveIntent, Nothing> {
    override val store = store(
        factory = storeFactory,
        initialState = ArchiveState(),
        logic = ArchiveLogic(sessionRepository = sessionRepository),
    )
}
