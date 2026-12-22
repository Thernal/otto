package io.thernal.otto.features.otto.impl.presentation.view.viewer

import androidx.lifecycle.ViewModel
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactory
import io.thernal.otto.core.presentation.api.store.StoreFactory
import io.thernal.otto.core.presentation.api.store.StoreOwner
import io.thernal.otto.core.presentation.api.store.store
import io.thernal.otto.core.presentation.api.viewmodel.assisted.AssistedFactory
import io.thernal.otto.features.otto.impl.domain.repository.OttoFileRepository
import io.thernal.otto.features.otto.impl.presentation.view.viewer.contract.OttoViewerState

class OttoViewerViewModel(
    fileId: String,
    storeFactory: StoreFactory,
    ottoFileRepository: OttoFileRepository,
) : ViewModel(),
    StoreOwner<OttoViewerState, Nothing, Nothing> {
    override val store = store(
        factory = storeFactory,
        initialState = OttoViewerState(),
        logic = OttoViewerLogic(fileId = fileId, ottoFileRepository = ottoFileRepository),
    )

    fun interface Factory :
        AssistedFactory,
        ManualViewModelAssistedFactory {
        fun create(fileId: String): OttoViewerViewModel
    }
}
