package io.thernal.otto.features.otto.impl.presentation.view.otto.file

import androidx.lifecycle.ViewModel
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactory
import io.thernal.otto.core.presentation.api.store.StoreFactory
import io.thernal.otto.core.presentation.api.store.StoreOwner
import io.thernal.otto.core.presentation.api.store.store
import io.thernal.otto.core.presentation.api.viewmodel.assisted.AssistedFactory
import io.thernal.otto.features.otto.impl.domain.repository.OttoFileRepository
import io.thernal.otto.features.otto.impl.presentation.view.otto.file.OttoFilesLogic
import io.thernal.otto.features.otto.impl.presentation.view.otto.file.contract.OttoFilesEffect
import io.thernal.otto.features.otto.impl.presentation.view.otto.file.contract.OttoFilesIntent
import io.thernal.otto.features.otto.impl.presentation.view.otto.file.contract.OttoFilesState
import kotlinx.coroutines.flow.first

class OttoFilesViewModel(
    fileId: String?,
    storeFactory: StoreFactory,
    ottoFileRepository: OttoFileRepository,
) : ViewModel(),
    StoreOwner<OttoFilesState, OttoFilesIntent, OttoFilesEffect> {
    override val store = store(
        factory = storeFactory,
        initialState = OttoFilesState(),
        logic = OttoFilesLogic(ottoFileRepository = ottoFileRepository, first = fileId),
    )

    fun interface Factory :
        AssistedFactory,
        ManualViewModelAssistedFactory {
        fun create(fileId: String?): OttoFilesViewModel
    }
}
