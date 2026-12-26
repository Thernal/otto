package io.thernal.otto.features.settings.wiring

import androidx.lifecycle.ViewModel
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.IntoMap
import dev.zacsweers.metro.Provides
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import io.thernal.otto.core.presentation.api.store.StoreFactory
import io.thernal.otto.core.storage.api.data.ThemePreferences
import io.thernal.otto.features.auth.api.domain.repository.AuthSharedRepository
import io.thernal.otto.features.people.api.domain.repository.PeopleSharedRepository
import io.thernal.otto.features.settings.impl.domain.repository.DeviceRepository
import io.thernal.otto.features.settings.impl.presentation.view.settings.SettingsViewModel

@BindingContainer
@ContributesTo(AppScope::class)
interface SettingsViewModelsModule {
    companion object {
        @Provides
        @IntoMap
        @ViewModelKey(SettingsViewModel::class)
        fun provideSettingsViewModel(
            storeFactory: StoreFactory,
            themePreferences: ThemePreferences,
            deviceRepository: DeviceRepository,
            authSharedRepository: AuthSharedRepository,
            peopleSharedRepository: PeopleSharedRepository,
        ): ViewModel {
            return SettingsViewModel(
                storeFactory = storeFactory,
                themePreferences = themePreferences,
                deviceRepository = deviceRepository,
                authSharedRepository = authSharedRepository,
                peopleSharedRepository = peopleSharedRepository,
            )
        }
    }
}
