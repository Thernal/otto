package io.thernal.otto.features.sessions.wiring

import androidx.compose.runtime.ProvidedValue
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.IntoSet
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.SingleIn
import io.thernal.otto.core.firebase.database.api.data.RealtimeDatabase
import io.thernal.otto.core.navigation.api.presentation.navigator.NavigationGraphProvider
import io.thernal.otto.core.platform.api.data.DatabaseServerClock
import io.thernal.otto.core.platform.api.data.PlatformContext
import io.thernal.otto.core.storage.api.data.KeyValueStore
import io.thernal.otto.core.storage.api.data.SoundPreferences
import io.thernal.otto.features.auth.api.domain.repository.AuthSharedRepository
import io.thernal.otto.features.commands.api.domain.repository.CommandSharedRepository
import io.thernal.otto.features.sessions.api.domain.repository.SessionSharedRepository
import io.thernal.otto.features.sessions.api.domain.repository.SpeechSharedRepository
import io.thernal.otto.features.sessions.api.domain.repository.WaitingMarkRepository
import io.thernal.otto.features.sessions.api.presentation.pane.LocalArchivePaneRenderer
import io.thernal.otto.features.sessions.api.presentation.pane.LocalTerminalPaneRenderer
import io.thernal.otto.features.sessions.impl.data.repository.DraftRepositoryImpl
import io.thernal.otto.features.sessions.impl.data.repository.LastScreenRepositoryImpl
import io.thernal.otto.features.sessions.impl.data.repository.PermissionModeRepositoryImpl
import io.thernal.otto.features.sessions.impl.data.repository.ReadingRepositoryImpl
import io.thernal.otto.features.sessions.impl.data.repository.RecordingRepositoryImpl
import io.thernal.otto.features.sessions.impl.data.repository.SessionNotesRepositoryImpl
import io.thernal.otto.features.sessions.impl.data.repository.SessionRepositoryImpl
import io.thernal.otto.features.sessions.impl.data.repository.SlashCommandRepositoryImpl
import io.thernal.otto.features.sessions.impl.data.repository.SpeechRepositoryImpl
import io.thernal.otto.features.sessions.impl.data.repository.TerminalTextRepositoryImpl
import io.thernal.otto.features.sessions.impl.data.repository.WaitingMarkRepositoryImpl
import io.thernal.otto.features.sessions.impl.data.source.AudioRemoteDataSourceImpl
import io.thernal.otto.features.sessions.impl.data.source.SessionRemoteDataSourceImpl
import io.thernal.otto.features.sessions.impl.data.source.historyLocalDataSource
import io.thernal.otto.features.sessions.impl.data.source.platformPlayerLocalDataSource
import io.thernal.otto.features.sessions.impl.data.source.platformRecorderLocalDataSource
import io.thernal.otto.features.sessions.impl.data.source.platformSpeechLocalDataSource
import io.thernal.otto.features.sessions.impl.domain.repository.DraftRepository
import io.thernal.otto.features.sessions.impl.domain.repository.LastScreenRepository
import io.thernal.otto.features.sessions.impl.domain.repository.PermissionModeRepository
import io.thernal.otto.features.sessions.impl.domain.repository.ReadingRepository
import io.thernal.otto.features.sessions.impl.domain.repository.RecordingRepository
import io.thernal.otto.features.sessions.impl.domain.repository.SessionNotesRepository
import io.thernal.otto.features.sessions.impl.domain.repository.SessionRepository
import io.thernal.otto.features.sessions.impl.domain.repository.SlashCommandRepository
import io.thernal.otto.features.sessions.impl.domain.repository.SpeechRepository
import io.thernal.otto.features.sessions.impl.domain.repository.TerminalTextRepository
import io.thernal.otto.features.sessions.impl.presentation.navigation.SessionsGraphProvider
import io.thernal.otto.features.sessions.impl.presentation.pane.ArchivePaneRendererImpl
import io.thernal.otto.features.sessions.impl.presentation.pane.TerminalPaneRendererImpl

@BindingContainer
@ContributesTo(AppScope::class)
interface SessionsProvidersModule {
    companion object {
        @Provides
        @SingleIn(AppScope::class)
        fun provideSessionRepository(
            realtimeDatabase: RealtimeDatabase,
            commandSharedRepository: CommandSharedRepository,
            platformContext: PlatformContext,
        ): SessionRepository {
            return SessionRepositoryImpl(
                sessionRemoteDataSource = SessionRemoteDataSourceImpl(realtimeDatabase = realtimeDatabase),
                commandSharedRepository = commandSharedRepository,
                historyLocalDataSource = historyLocalDataSource(platformContext = platformContext),
            )
        }

        @Provides
        fun provideSessionSharedRepository(sessionRepository: SessionRepository): SessionSharedRepository {
            return sessionRepository
        }

        /** One for the app: a session's menu read once serves its next chat. */
        @Provides
        @SingleIn(AppScope::class)
        fun provideSlashCommandRepository(commandSharedRepository: CommandSharedRepository): SlashCommandRepository {
            return SlashCommandRepositoryImpl(commandSharedRepository = commandSharedRepository)
        }

        /** One for the app: a draft outlives the screen it was typed on. */
        @Provides
        @SingleIn(AppScope::class)
        fun provideDraftRepository(): DraftRepository {
            return DraftRepositoryImpl()
        }

        /** One for the app: a mark is written over the ones read just before it. */
        @Provides
        @SingleIn(AppScope::class)
        fun provideWaitingMarkRepository(keyValueStore: KeyValueStore): WaitingMarkRepository {
            return WaitingMarkRepositoryImpl(keyValueStore = keyValueStore)
        }

        @Provides
        fun providePermissionModeRepository(keyValueStore: KeyValueStore): PermissionModeRepository {
            return PermissionModeRepositoryImpl(keyValueStore = keyValueStore)
        }

        /** One for the app: a terminal left is there when it is opened again. */
        @Provides
        @SingleIn(AppScope::class)
        fun provideLastScreenRepository(): LastScreenRepository {
            return LastScreenRepositoryImpl()
        }

        /** One for the app: the comments on a terminal left are there when it is opened again. */
        @Provides
        @SingleIn(AppScope::class)
        fun provideSessionNotesRepository(): SessionNotesRepository {
            return SessionNotesRepositoryImpl()
        }

        @Provides
        fun provideTerminalTextRepository(keyValueStore: KeyValueStore): TerminalTextRepository {
            return TerminalTextRepositoryImpl(keyValueStore = keyValueStore)
        }

        @Provides
        fun provideSpeechRepository(
            platformContext: PlatformContext,
            soundPreferences: SoundPreferences,
        ): SpeechRepository {
            return SpeechRepositoryImpl(
                speechLocalDataSource = platformSpeechLocalDataSource(platformContext = platformContext),
                soundPreferences = soundPreferences,
            )
        }

        @Provides
        fun provideSpeechSharedRepository(speechRepository: SpeechRepository): SpeechSharedRepository {
            return speechRepository
        }

        /** One recorder for the app: a recording left running is dropped when the next starts. */
        @Provides
        @SingleIn(AppScope::class)
        fun provideRecordingRepository(
            platformContext: PlatformContext,
            realtimeDatabase: RealtimeDatabase,
            authSharedRepository: AuthSharedRepository,
            commandSharedRepository: CommandSharedRepository,
        ): RecordingRepository {
            return RecordingRepositoryImpl(
                recorderLocalDataSource = platformRecorderLocalDataSource(platformContext = platformContext),
                audioRemoteDataSource = AudioRemoteDataSourceImpl(realtimeDatabase = realtimeDatabase),
                serverClock = DatabaseServerClock(realtimeDatabase = realtimeDatabase),
                authSharedRepository = authSharedRepository,
                commandSharedRepository = commandSharedRepository,
            )
        }

        /** One player for the app: what plays stops when the next starts, as its screen's logic cancels it. */
        @Provides
        @SingleIn(AppScope::class)
        fun provideReadingRepository(
            platformContext: PlatformContext,
            commandSharedRepository: CommandSharedRepository,
        ): ReadingRepository {
            return ReadingRepositoryImpl(
                playerLocalDataSource = platformPlayerLocalDataSource(platformContext = platformContext),
                commandSharedRepository = commandSharedRepository,
            )
        }

        @Provides
        @IntoSet
        fun provideArchivePaneRendererValue(): ProvidedValue<*> {
            return LocalArchivePaneRenderer provides ArchivePaneRendererImpl()
        }

        @Provides
        @IntoSet
        fun provideTerminalPaneRendererValue(): ProvidedValue<*> {
            return LocalTerminalPaneRenderer provides TerminalPaneRendererImpl()
        }

        @Provides
        @IntoSet
        fun provideSessionsGraphProvider(): NavigationGraphProvider {
            return SessionsGraphProvider()
        }
    }
}
