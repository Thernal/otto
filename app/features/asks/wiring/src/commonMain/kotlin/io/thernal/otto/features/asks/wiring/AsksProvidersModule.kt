package io.thernal.otto.features.asks.wiring

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.SingleIn
import io.thernal.otto.features.commands.api.domain.repository.CommandSharedRepository
import io.thernal.otto.features.asks.impl.data.repository.AskRepositoryImpl
import io.thernal.otto.features.asks.impl.data.source.AskRemoteDataSourceImpl
import io.thernal.otto.features.asks.impl.domain.repository.AskRepository
import io.thernal.otto.features.asks.api.domain.repository.AskSharedRepository
import io.thernal.otto.core.firebase.database.api.data.RealtimeDatabase

@BindingContainer
@ContributesTo(AppScope::class)
interface AsksProvidersModule {
    companion object {
        @Provides
        @SingleIn(AppScope::class)
        fun provideAskRepository(
            commandSharedRepository: CommandSharedRepository,
            realtimeDatabase: RealtimeDatabase,
        ): AskRepository {
            return AskRepositoryImpl(
                commandSharedRepository = commandSharedRepository,
                askRemoteDataSource = AskRemoteDataSourceImpl(realtimeDatabase = realtimeDatabase),
            )
        }

        @Provides
        fun provideAskSharedRepository(askRepository: AskRepository): AskSharedRepository {
            return askRepository
        }
    }
}
