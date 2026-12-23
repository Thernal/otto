package io.thernal.otto.features.otto.wiring

import androidx.lifecycle.ViewModel
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.IntoMap
import dev.zacsweers.metro.Provides
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactory
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactoryKey
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import io.thernal.otto.core.presentation.api.store.StoreFactory
import io.thernal.otto.features.otto.impl.domain.repository.OttoFileRepository
import io.thernal.otto.features.otto.impl.domain.repository.OttoRepository
import io.thernal.otto.features.otto.impl.presentation.view.otto.OttoViewModel
import io.thernal.otto.features.otto.impl.presentation.view.otto.file.OttoFilesViewModel
import io.thernal.otto.features.otto.impl.presentation.view.viewer.OttoViewerViewModel
import io.thernal.otto.features.sessions.api.domain.repository.SessionSharedRepository

@BindingContainer
@ContributesTo(AppScope::class)
interface OttoViewModelsModule {
    companion object {
        @Provides
        @IntoMap
        @ViewModelKey(OttoViewModel::class)
        fun provideOttoViewModel(
            storeFactory: StoreFactory,
            ottoRepository: OttoRepository,
            sessionSharedRepository: SessionSharedRepository,
        ): ViewModel {
            return OttoViewModel(
                storeFactory = storeFactory,
                ottoRepository = ottoRepository,
                sessionSharedRepository = sessionSharedRepository,
            )
        }

        @Provides
        @IntoMap
        @ManualViewModelAssistedFactoryKey(OttoFilesViewModel.Factory::class)
        fun provideOttoFilesViewModelFactory(
            storeFactory: StoreFactory,
            ottoFileRepository: OttoFileRepository,
        ): ManualViewModelAssistedFactory {
            return OttoFilesViewModel.Factory { fileId ->
                OttoFilesViewModel(
                    fileId = fileId,
                    storeFactory = storeFactory,
                    ottoFileRepository = ottoFileRepository,
                )
            }
        }

        @Provides
        @IntoMap
        @ManualViewModelAssistedFactoryKey(OttoViewerViewModel.Factory::class)
        fun provideOttoViewerViewModelFactory(
            storeFactory: StoreFactory,
            ottoFileRepository: OttoFileRepository,
        ): ManualViewModelAssistedFactory {
            return OttoViewerViewModel.Factory { fileId ->
                OttoViewerViewModel(
                    fileId = fileId,
                    storeFactory = storeFactory,
                    ottoFileRepository = ottoFileRepository,
                )
            }
        }
    }
}
