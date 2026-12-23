package io.thernal.otto.features.home.wiring

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.IntoSet
import dev.zacsweers.metro.Provides
import io.thernal.otto.core.navigation.api.presentation.navigator.NavigationGraphProvider
import io.thernal.otto.core.storage.api.data.KeyValueStore
import io.thernal.otto.features.commands.api.domain.repository.CommandSharedRepository
import io.thernal.otto.features.home.impl.data.repository.HomeRepositoryImpl
import io.thernal.otto.features.home.impl.data.repository.NameRepositoryImpl
import io.thernal.otto.features.home.impl.domain.repository.HomeRepository
import io.thernal.otto.features.home.impl.domain.repository.NameRepository
import io.thernal.otto.features.home.impl.presentation.navigation.HomeGraphProvider

@BindingContainer
@ContributesTo(AppScope::class)
interface HomeProvidersModule {
    companion object {
        @Provides
        @IntoSet
        fun provideHomeGraphProvider(): NavigationGraphProvider {
            return HomeGraphProvider()
        }

        @Provides
        fun provideHomeRepository(keyValueStore: KeyValueStore): HomeRepository {
            return HomeRepositoryImpl(keyValueStore = keyValueStore)
        }

        @Provides
        fun provideNameRepository(
            keyValueStore: KeyValueStore,
            commandSharedRepository: CommandSharedRepository,
        ): NameRepository {
            return NameRepositoryImpl(
                keyValueStore = keyValueStore,
                commandSharedRepository = commandSharedRepository,
            )
        }
    }
}
