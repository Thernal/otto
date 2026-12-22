package io.thernal.otto.features.auth.wiring

import io.thernal.otto.features.auth.api.domain.repository.AuthSharedRepository
import io.thernal.otto.features.auth.impl.data.repository.AuthRepositoryImpl
import io.thernal.otto.features.auth.impl.data.source.AccessRuntimeDataSource
import io.thernal.otto.features.auth.impl.data.source.DeviceRemoteDataSourceImpl
import io.thernal.otto.features.auth.impl.data.source.PairingLocalDataSource
import io.thernal.otto.features.auth.impl.data.source.PairingRemoteDataSourceImpl
import io.thernal.otto.features.auth.impl.data.source.platformDeviceLocalDataSource
import io.thernal.otto.features.auth.impl.data.source.platformSessionRuntimeDataSource
import io.thernal.otto.features.auth.impl.domain.repository.AuthRepository
import io.thernal.otto.features.auth.impl.presentation.navigation.AuthGraphProvider
import io.thernal.otto.features.auth.impl.presentation.navigation.AuthGuard
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.IntoSet
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.SingleIn
import io.thernal.otto.core.firebase.database.api.data.RealtimeDatabase
import io.thernal.otto.core.firebase.auth.api.data.SocialSignIn
import io.thernal.otto.core.firebase.messaging.api.data.PushMessaging
import io.thernal.otto.core.navigation.api.presentation.guard.NavigationGuard
import io.thernal.otto.core.navigation.api.presentation.navigator.NavigationGraphProvider
import io.thernal.otto.core.platform.api.domain.AppWork
import io.thernal.otto.core.storage.api.data.KeyValueStore

@BindingContainer
@ContributesTo(AppScope::class)
interface AuthProvidersModule {
    companion object {
        /** One for the app's run: its access state is what the guard reads. */
        @Provides
        @SingleIn(AppScope::class)
        fun provideAuthRepository(
            socialSignIn: SocialSignIn,
            pushMessaging: PushMessaging,
            keyValueStore: KeyValueStore,
            realtimeDatabase: RealtimeDatabase,
        ): AuthRepository {
            val sessionRuntimeDataSource = platformSessionRuntimeDataSource()
            val pairingLocalDataSource = PairingLocalDataSource(keyValueStore = keyValueStore)
            return AuthRepositoryImpl(
                socialSignIn = socialSignIn,
                pushMessaging = pushMessaging,
                accessRuntimeDataSource = AccessRuntimeDataSource(
                    sessionRuntimeDataSource = sessionRuntimeDataSource,
                    pairingLocalDataSource = pairingLocalDataSource,
                ),
                sessionRuntimeDataSource = sessionRuntimeDataSource,
                deviceLocalDataSource = platformDeviceLocalDataSource(),
                pairingLocalDataSource = pairingLocalDataSource,
                pairingRemoteDataSource = PairingRemoteDataSourceImpl(realtimeDatabase = realtimeDatabase),
                deviceRemoteDataSource = DeviceRemoteDataSourceImpl(realtimeDatabase = realtimeDatabase),
            )
        }

        @Provides
        fun provideAuthSharedRepository(authRepository: AuthRepository): AuthSharedRepository {
            return authRepository
        }

        @Provides
        @IntoSet
        fun provideDeviceSyncWork(authRepository: AuthRepository): AppWork {
            return AppWork { authRepository.syncDevice() }
        }

        @Provides
        @IntoSet
        fun provideAuthGuard(authRepository: AuthRepository): NavigationGuard {
            return AuthGuard(authRepository = authRepository)
        }

        @Provides
        @IntoSet
        fun provideAuthGraphProvider(): NavigationGraphProvider {
            return AuthGraphProvider()
        }
    }
}
