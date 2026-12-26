package io.thernal.otto.features.settings.impl.presentation.view.settings

import androidx.lifecycle.ViewModel
import io.thernal.otto.core.presentation.api.store.StoreFactory
import io.thernal.otto.core.presentation.api.store.StoreOwner
import io.thernal.otto.core.presentation.api.store.store
import io.thernal.otto.core.storage.api.data.ThemePreferences
import io.thernal.otto.features.auth.api.domain.repository.AuthSharedRepository
import io.thernal.otto.features.people.api.domain.repository.PeopleSharedRepository
import io.thernal.otto.features.settings.impl.domain.repository.DeviceRepository
import io.thernal.otto.features.settings.impl.presentation.view.settings.contract.SettingsEffect
import io.thernal.otto.features.settings.impl.presentation.view.settings.contract.SettingsIntent
import io.thernal.otto.features.settings.impl.presentation.view.settings.contract.SettingsState

class SettingsViewModel(
    storeFactory: StoreFactory,
    themePreferences: ThemePreferences,
    deviceRepository: DeviceRepository,
    authSharedRepository: AuthSharedRepository,
    peopleSharedRepository: PeopleSharedRepository,
) : ViewModel(),
    StoreOwner<SettingsState, SettingsIntent, SettingsEffect> {
    override val store = store(
        factory = storeFactory,
        initialState = SettingsState(),
        logic = SettingsLogic(
            themePreferences = themePreferences,
            deviceRepository = deviceRepository,
            authSharedRepository = authSharedRepository,
            peopleSharedRepository = peopleSharedRepository,
        ),
    )
}
