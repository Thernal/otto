package io.thernal.otto.features.settings.wiring

import androidx.compose.runtime.ProvidedValue
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.IntoSet
import dev.zacsweers.metro.Provides
import io.thernal.otto.core.firebase.database.api.data.RealtimeDatabase
import io.thernal.otto.features.auth.api.domain.repository.AuthSharedRepository
import io.thernal.otto.features.commands.api.domain.repository.CommandSharedRepository
import io.thernal.otto.features.otto.api.domain.repository.OttoSharedRepository
import io.thernal.otto.features.settings.impl.data.repository.DeviceRepositoryImpl
import io.thernal.otto.features.settings.impl.data.source.DeviceRemoteDataSourceImpl
import io.thernal.otto.features.settings.impl.domain.repository.DeviceRepository
import io.thernal.otto.features.settings.api.presentation.pane.LocalSettingsPaneRenderer
import io.thernal.otto.features.settings.impl.presentation.pane.SettingsPaneRendererImpl

@BindingContainer
@ContributesTo(AppScope::class)
interface SettingsProvidersModule {
    companion object {
        @Provides
        @IntoSet
        fun provideSettingsPaneRendererValue(): ProvidedValue<*> {
            return LocalSettingsPaneRenderer provides SettingsPaneRendererImpl()
        }

        @Provides
        fun provideDeviceRepository(
            realtimeDatabase: RealtimeDatabase,
            commandSharedRepository: CommandSharedRepository,
            authSharedRepository: AuthSharedRepository,
            ottoSharedRepository: OttoSharedRepository,
        ): DeviceRepository {
            return DeviceRepositoryImpl(
                deviceRemoteDataSource = DeviceRemoteDataSourceImpl(realtimeDatabase = realtimeDatabase),
                commandSharedRepository = commandSharedRepository,
                authSharedRepository = authSharedRepository,
                ottoSharedRepository = ottoSharedRepository,
            )
        }
    }
}
