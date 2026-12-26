package io.thernal.otto.features.people.wiring

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.IntoSet
import dev.zacsweers.metro.Provides
import io.thernal.otto.core.firebase.database.api.data.RealtimeDatabase
import io.thernal.otto.core.navigation.api.presentation.deeplink.DeepLinkHandler
import io.thernal.otto.core.navigation.api.presentation.navigator.NavigationGraphProvider
import io.thernal.otto.core.platform.api.data.PlatformContext
import io.thernal.otto.features.commands.api.domain.repository.CommandSharedRepository
import io.thernal.otto.features.people.api.domain.repository.PeopleSharedRepository
import io.thernal.otto.features.people.impl.data.repository.PeopleRepositoryImpl
import io.thernal.otto.features.people.impl.data.source.PeopleRemoteDataSourceImpl
import io.thernal.otto.features.people.impl.data.source.platformProjectKeyLocalDataSource
import io.thernal.otto.features.people.impl.domain.repository.PeopleRepository
import io.thernal.otto.features.people.impl.presentation.navigation.PeopleDeepLinkHandler
import io.thernal.otto.features.people.impl.presentation.navigation.PeopleGraphProvider

@BindingContainer
@ContributesTo(AppScope::class)
interface PeopleProvidersModule {
    companion object {
        @Provides
        fun providePeopleRepository(
            realtimeDatabase: RealtimeDatabase,
            commandSharedRepository: CommandSharedRepository,
            platformContext: PlatformContext,
        ): PeopleRepository {
            return PeopleRepositoryImpl(
                peopleRemoteDataSource = PeopleRemoteDataSourceImpl(realtimeDatabase = realtimeDatabase),
                projectKeyLocalDataSource = platformProjectKeyLocalDataSource(platformContext = platformContext),
                commandSharedRepository = commandSharedRepository,
            )
        }

        @Provides
        fun providePeopleSharedRepository(peopleRepository: PeopleRepository): PeopleSharedRepository {
            return peopleRepository
        }

        @Provides
        @IntoSet
        fun providePeopleGraphProvider(): NavigationGraphProvider {
            return PeopleGraphProvider()
        }

        @Provides
        @IntoSet
        fun providePeopleDeepLinkHandler(): DeepLinkHandler {
            return PeopleDeepLinkHandler()
        }
    }
}
