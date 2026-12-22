package io.thernal.otto.features.commands.wiring

import io.thernal.otto.features.auth.api.domain.repository.AuthSharedRepository
import io.thernal.otto.features.commands.api.domain.repository.CommandSharedRepository
import io.thernal.otto.features.commands.impl.data.repository.CommandRepositoryImpl
import io.thernal.otto.features.commands.impl.data.source.CommandRemoteDataSourceImpl
import io.thernal.otto.features.commands.impl.domain.repository.CommandRepository
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.SingleIn
import io.thernal.otto.core.firebase.database.api.data.RealtimeDatabase
import io.thernal.otto.core.platform.api.data.DatabaseServerClock

@BindingContainer
@ContributesTo(AppScope::class)
interface CommandsProvidersModule {
    companion object {
        @Provides
        @SingleIn(AppScope::class)
        fun provideCommandRepository(
            authSharedRepository: AuthSharedRepository,
            realtimeDatabase: RealtimeDatabase,
        ): CommandRepository {
            return CommandRepositoryImpl(
                authSharedRepository = authSharedRepository,
                commandRemoteDataSource = CommandRemoteDataSourceImpl(realtimeDatabase = realtimeDatabase),
                serverClock = DatabaseServerClock(realtimeDatabase = realtimeDatabase),
            )
        }

        @Provides
        fun provideCommandSharedRepository(commandRepository: CommandRepository): CommandSharedRepository {
            return commandRepository
        }
    }
}
