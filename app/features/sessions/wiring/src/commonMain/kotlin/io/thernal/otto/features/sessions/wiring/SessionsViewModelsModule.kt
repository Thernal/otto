package io.thernal.otto.features.sessions.wiring

import androidx.lifecycle.ViewModel
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.IntoMap
import dev.zacsweers.metro.Provides
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactory
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactoryKey
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import io.thernal.otto.core.presentation.api.store.StoreFactory
import io.thernal.otto.features.asks.api.domain.repository.AskSharedRepository
import io.thernal.otto.features.commands.api.domain.repository.CommandSharedRepository
import io.thernal.otto.features.otto.api.domain.repository.OttoSharedRepository
import io.thernal.otto.features.sessions.api.domain.repository.WaitingMarkRepository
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
import io.thernal.otto.features.sessions.impl.presentation.view.archive.ArchiveViewModel
import io.thernal.otto.features.sessions.impl.presentation.view.chat.ChatViewModel
import io.thernal.otto.features.sessions.impl.presentation.view.closed.ClosedChatViewModel
import io.thernal.otto.features.sessions.impl.presentation.view.group.GroupViewModel
import io.thernal.otto.features.sessions.impl.presentation.view.load.LoadViewModel
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.NewAgentViewModel

@BindingContainer
@ContributesTo(AppScope::class)
interface SessionsViewModelsModule {
    companion object {
        @Provides
        @IntoMap
        @ManualViewModelAssistedFactoryKey(ChatViewModel.Factory::class)
        @Suppress("LongParameterList") // What the Chat's ViewModel takes, each repository its own.
        fun provideChatViewModelFactory(
            storeFactory: StoreFactory,
            sessionRepository: SessionRepository,
            draftRepository: DraftRepository,
            commandSharedRepository: CommandSharedRepository,
            askSharedRepository: AskSharedRepository,
            waitingMarkRepository: WaitingMarkRepository,
            speechRepository: SpeechRepository,
            slashCommandRepository: SlashCommandRepository,
            recordingRepository: RecordingRepository,
            readingRepository: ReadingRepository,
            ottoSharedRepository: OttoSharedRepository,
        ): ManualViewModelAssistedFactory {
            return ChatViewModel.Factory { macId, sessionId, anchor ->
                ChatViewModel(
                    macId = macId,
                    sessionId = sessionId,
                    anchor = anchor,
                    storeFactory = storeFactory,
                    sessionRepository = sessionRepository,
                    draftRepository = draftRepository,
                    commandSharedRepository = commandSharedRepository,
                    askSharedRepository = askSharedRepository,
                    waitingMarkRepository = waitingMarkRepository,
                    speechRepository = speechRepository,
                    slashCommandRepository = slashCommandRepository,
                    recordingRepository = recordingRepository,
                    readingRepository = readingRepository,
                    ottoSharedRepository = ottoSharedRepository,
                )
            }
        }

        @Provides
        @IntoMap
        @ManualViewModelAssistedFactoryKey(GroupViewModel.Factory::class)
        @Suppress("LongParameterList") // What the terminal's page takes, each repository its own.
        fun provideGroupViewModelFactory(
            storeFactory: StoreFactory,
            sessionRepository: SessionRepository,
            askSharedRepository: AskSharedRepository,
            commandSharedRepository: CommandSharedRepository,
            waitingMarkRepository: WaitingMarkRepository,
            terminalTextRepository: TerminalTextRepository,
            lastScreenRepository: LastScreenRepository,
            sessionNotesRepository: SessionNotesRepository,
            ottoSharedRepository: OttoSharedRepository,
        ): ManualViewModelAssistedFactory {
            return GroupViewModel.Factory { place ->
                GroupViewModel(
                    place = place,
                    storeFactory = storeFactory,
                    sessionRepository = sessionRepository,
                    askSharedRepository = askSharedRepository,
                    commandSharedRepository = commandSharedRepository,
                    waitingMarkRepository = waitingMarkRepository,
                    terminalTextRepository = terminalTextRepository,
                    lastScreenRepository = lastScreenRepository,
                    sessionNotesRepository = sessionNotesRepository,
                    ottoSharedRepository = ottoSharedRepository,
                )
            }
        }

        @Provides
        @IntoMap
        @ManualViewModelAssistedFactoryKey(NewAgentViewModel.Factory::class)
        fun provideNewAgentViewModelFactory(
            storeFactory: StoreFactory,
            sessionRepository: SessionRepository,
            permissionModeRepository: PermissionModeRepository,
            draftRepository: DraftRepository,
        ): ManualViewModelAssistedFactory {
            return NewAgentViewModel.Factory { route ->
                NewAgentViewModel(
                    route = route,
                    storeFactory = storeFactory,
                    sessionRepository = sessionRepository,
                    permissionModeRepository = permissionModeRepository,
                    draftRepository = draftRepository,
                )
            }
        }

        @Provides
        @IntoMap
        @ViewModelKey(ArchiveViewModel::class)
        fun provideArchiveViewModel(
            storeFactory: StoreFactory,
            sessionRepository: SessionRepository,
        ): ViewModel {
            return ArchiveViewModel(storeFactory = storeFactory, sessionRepository = sessionRepository)
        }

        @Provides
        @IntoMap
        @ManualViewModelAssistedFactoryKey(ClosedChatViewModel.Factory::class)
        fun provideClosedChatViewModelFactory(
            storeFactory: StoreFactory,
            sessionRepository: SessionRepository,
        ): ManualViewModelAssistedFactory {
            return ClosedChatViewModel.Factory { agent ->
                ClosedChatViewModel(agent = agent, storeFactory = storeFactory, sessionRepository = sessionRepository)
            }
        }

        @Provides
        @IntoMap
        @ManualViewModelAssistedFactoryKey(LoadViewModel.Factory::class)
        fun provideLoadViewModelFactory(
            storeFactory: StoreFactory,
            sessionRepository: SessionRepository,
        ): ManualViewModelAssistedFactory {
            return LoadViewModel.Factory { route ->
                LoadViewModel(route = route, storeFactory = storeFactory, sessionRepository = sessionRepository)
            }
        }
    }
}
