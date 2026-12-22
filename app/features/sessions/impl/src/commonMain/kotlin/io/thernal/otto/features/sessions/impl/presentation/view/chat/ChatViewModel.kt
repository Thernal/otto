package io.thernal.otto.features.sessions.impl.presentation.view.chat

import androidx.lifecycle.ViewModel
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactory
import io.thernal.otto.core.presentation.api.store.StoreFactory
import io.thernal.otto.core.presentation.api.store.StoreOwner
import io.thernal.otto.core.presentation.api.store.store
import io.thernal.otto.core.presentation.api.viewmodel.assisted.AssistedFactory
import io.thernal.otto.features.asks.api.domain.repository.AskSharedRepository
import io.thernal.otto.features.commands.api.domain.repository.CommandSharedRepository
import io.thernal.otto.features.otto.api.domain.repository.OttoSharedRepository
import io.thernal.otto.features.sessions.api.domain.repository.FinishedSeenRepository
import io.thernal.otto.features.sessions.api.presentation.navigation.SessionAnchor
import io.thernal.otto.features.sessions.impl.domain.repository.DraftRepository
import io.thernal.otto.features.sessions.impl.domain.repository.ReadingRepository
import io.thernal.otto.features.sessions.impl.domain.repository.RecordingRepository
import io.thernal.otto.features.sessions.impl.domain.repository.SessionRepository
import io.thernal.otto.features.sessions.impl.domain.repository.SlashCommandRepository
import io.thernal.otto.features.sessions.impl.domain.repository.SpeechRepository
import io.thernal.otto.features.sessions.impl.presentation.view.chat.contract.ChatEffect
import io.thernal.otto.features.sessions.impl.presentation.view.chat.contract.ChatIntent
import io.thernal.otto.features.sessions.impl.presentation.view.chat.contract.ChatState

@Suppress("LongParameterList") // The Chat's logic and its voice and attachment slices, each with its own repository.
class ChatViewModel(
    macId: String,
    sessionId: String,
    anchor: SessionAnchor?,
    storeFactory: StoreFactory,
    sessionRepository: SessionRepository,
    draftRepository: DraftRepository,
    commandSharedRepository: CommandSharedRepository,
    askSharedRepository: AskSharedRepository,
    finishedSeenRepository: FinishedSeenRepository,
    speechRepository: SpeechRepository,
    slashCommandRepository: SlashCommandRepository,
    recordingRepository: RecordingRepository,
    readingRepository: ReadingRepository,
    ottoSharedRepository: OttoSharedRepository,
) : ViewModel(),
    StoreOwner<ChatState, ChatIntent, ChatEffect> {
    override val store = store(
        factory = storeFactory,
        initialState = ChatState(anchor = anchor),
        logic = ChatLogic(
            macId = macId,
            sessionId = sessionId,
            sessionRepository = sessionRepository,
            draftRepository = draftRepository,
            commandSharedRepository = commandSharedRepository,
            askSharedRepository = askSharedRepository,
            finishedSeenRepository = finishedSeenRepository,
            speechRepository = speechRepository,
            slashCommandRepository = slashCommandRepository,
            recordingRepository = recordingRepository,
            readingRepository = readingRepository,
            ottoSharedRepository = ottoSharedRepository,
        ),
    )

    fun interface Factory :
        AssistedFactory,
        ManualViewModelAssistedFactory {
        fun create(
            macId: String,
            sessionId: String,
            anchor: SessionAnchor?,
        ): ChatViewModel
    }
}
