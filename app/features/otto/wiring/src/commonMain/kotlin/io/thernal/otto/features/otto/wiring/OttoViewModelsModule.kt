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
import io.thernal.otto.core.navigation.api.presentation.deeplink.DeepLinkIngress
import io.thernal.otto.core.presentation.api.store.StoreFactory
import io.thernal.otto.features.otto.impl.domain.repository.OttoFileRepository
import io.thernal.otto.features.otto.impl.domain.repository.OttoRepository
import io.thernal.otto.features.otto.impl.presentation.view.otto.OttoViewModel
import io.thernal.otto.features.otto.impl.presentation.view.viewer.OttoViewerViewModel
import io.thernal.otto.features.sessions.api.domain.repository.SessionSharedRepository
import io.thernal.otto.features.sessions.api.domain.repository.SpeechSharedRepository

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
            ottoFileRepository: OttoFileRepository,
            sessionSharedRepository: SessionSharedRepository,
            speechSharedRepository: SpeechSharedRepository,
            deepLinkIngress: DeepLinkIngress,
        ): ViewModel {
            return OttoViewModel(
                storeFactory = storeFactory,
                ottoRepository = ottoRepository,
                ottoFileRepository = ottoFileRepository,
                sessionSharedRepository = sessionSharedRepository,
                speechSharedRepository = speechSharedRepository,
                deepLinkIngress = deepLinkIngress,
            )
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
