package io.thernal.otto.features.otto.wiring

import io.thernal.otto.features.otto.impl.presentation.view.otto.photo.OttoPickersImpl
import io.thernal.otto.features.otto.api.presentation.picker.LocalOttoPickers
import io.thernal.otto.features.otto.impl.data.repository.OttoSharedRepositoryImpl
import io.thernal.otto.features.auth.api.domain.repository.AuthSharedRepository
import io.thernal.otto.features.commands.api.domain.repository.CommandSharedRepository
import io.thernal.otto.features.otto.api.domain.repository.OttoSharedRepository
import io.thernal.otto.features.otto.impl.data.repository.OttoRepositoryImpl
import io.thernal.otto.features.otto.impl.data.source.OttoLocalDataSource
import io.thernal.otto.features.otto.impl.data.source.OttoRemoteDataSourceImpl
import io.thernal.otto.features.otto.impl.data.repository.OttoFileRepositoryImpl
import io.thernal.otto.features.otto.impl.data.source.OttoDao
import io.thernal.otto.features.otto.impl.data.source.ottoDao
import io.thernal.otto.features.otto.impl.data.source.ottoFileStorage
import io.thernal.otto.features.otto.impl.data.source.ottoLog
import io.thernal.otto.features.otto.impl.domain.repository.OttoFileRepository
import io.thernal.otto.features.otto.impl.data.source.ottoScreenLock
import io.thernal.otto.features.otto.impl.data.source.ottoSignatureVerifier
import io.thernal.otto.features.otto.impl.data.source.ottoUriReader
import io.thernal.otto.features.otto.impl.domain.repository.OttoRepository
import io.thernal.otto.features.otto.api.presentation.navigation.OttoDeepLinks
import io.thernal.otto.features.otto.impl.presentation.navigation.OttoDeepLinkHandler
import io.thernal.otto.features.otto.impl.presentation.navigation.OttoGraphProvider
import io.thernal.otto.features.otto.api.presentation.pane.LocalOttoPaneRenderer
import io.thernal.otto.features.otto.impl.presentation.pane.OttoPaneRendererImpl
import androidx.compose.runtime.ProvidedValue
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.IntoSet
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.SingleIn
import io.thernal.otto.core.firebase.database.api.data.RealtimeDatabase
import io.thernal.otto.core.platform.api.data.DatabaseServerClock
import io.thernal.otto.core.navigation.api.domain.DeepLinkBase
import io.thernal.otto.core.navigation.api.presentation.deeplink.DeepLinkHandler
import io.thernal.otto.core.navigation.api.presentation.navigator.NavigationGraphProvider
import io.thernal.otto.core.platform.api.data.PlatformContext
import io.thernal.otto.core.platform.api.domain.AppWork
import io.thernal.otto.core.storage.api.data.KeyValueStore

@BindingContainer
@ContributesTo(AppScope::class)
interface OttoProvidersModule {
    companion object {
        /** One database for the app's run: the screens read what the sync writes. */
        @Provides
        @SingleIn(AppScope::class)
        fun provideOttoDao(platformContext: PlatformContext): OttoDao {
            return ottoDao(platformContext = platformContext)
        }

        @Provides
        @SingleIn(AppScope::class)
        fun provideOttoRepository(
            platformContext: PlatformContext,
            ottoDao: OttoDao,
            realtimeDatabase: RealtimeDatabase,
            keyValueStore: KeyValueStore,
            authSharedRepository: AuthSharedRepository,
            commandSharedRepository: CommandSharedRepository,
        ): OttoRepository {
            return OttoRepositoryImpl(
                authSharedRepository = authSharedRepository,
                commandSharedRepository = commandSharedRepository,
                ottoRemoteDataSource = OttoRemoteDataSourceImpl(realtimeDatabase = realtimeDatabase),
                ottoLocalDataSource = OttoLocalDataSource(keyValueStore = keyValueStore),
                ottoDao = ottoDao,
                screenLock = ottoScreenLock(platformContext = platformContext),
                signatureVerifier = ottoSignatureVerifier(),
                uriReader = ottoUriReader(platformContext = platformContext),
                serverClock = DatabaseServerClock(realtimeDatabase = realtimeDatabase),
            )
        }

        @Provides
        @SingleIn(AppScope::class)
        fun provideOttoFileRepository(
            platformContext: PlatformContext,
            ottoDao: OttoDao,
            realtimeDatabase: RealtimeDatabase,
        ): OttoFileRepository {
            return OttoFileRepositoryImpl(
                realtimeDatabase = realtimeDatabase,
                ottoDao = ottoDao,
                storage = ottoFileStorage(platformContext = platformContext),
                log = ottoLog(),
            )
        }

        @Provides
        fun provideOttoSharedRepository(ottoRepository: OttoRepository): OttoSharedRepository {
            return OttoSharedRepositoryImpl(ottoRepository = ottoRepository)
        }

        @Provides
        @IntoSet
        fun provideOttoSyncWork(ottoRepository: OttoRepository): AppWork {
            return AppWork { ottoRepository.sync() }
        }

        @Provides
        @IntoSet
        fun provideOttoGraphProvider(): NavigationGraphProvider {
            return OttoGraphProvider()
        }

        @Provides
        @IntoSet
        fun provideOttoPaneRendererValue(): ProvidedValue<*> {
            return LocalOttoPaneRenderer provides OttoPaneRendererImpl()
        }

        @Provides
        @IntoSet
        fun provideOttoPickersValue(): ProvidedValue<*> {
            return LocalOttoPickers provides OttoPickersImpl()
        }

        @Provides
        @IntoSet
        fun provideOttoDeepLinkBase(): DeepLinkBase {
            return DeepLinkBase(OttoDeepLinks.SCHEME)
        }

        @Provides
        @IntoSet
        fun provideOttoDeepLinkHandler(): DeepLinkHandler {
            return OttoDeepLinkHandler()
        }
    }
}
