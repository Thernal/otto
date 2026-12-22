package io.thernal.otto.features.asks.wiring

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.IntoSet
import dev.zacsweers.metro.Provides
import io.thernal.otto.features.asks.impl.data.repository.AgentRestartRepositoryImpl
import io.thernal.otto.features.asks.impl.domain.repository.AskRepository
import io.thernal.otto.features.asks.impl.presentation.notification.AskNotifications
import io.thernal.otto.core.firebase.messaging.api.data.PushRenderer
import io.thernal.otto.core.platform.api.domain.AppStart
import io.thernal.otto.features.commands.api.domain.repository.CommandSharedRepository
import io.thernal.otto.features.sessions.api.domain.repository.SessionSharedRepository

@BindingContainer
@ContributesTo(AppScope::class)
interface AsksAndroidProvidersModule {
    companion object {
        /** Before any push: one that woke the process for an ask is drawn with its buttons. */
        @Provides
        @IntoSet
        fun provideAskNotificationsStart(
            askRepository: AskRepository,
            commandSharedRepository: CommandSharedRepository,
            sessionSharedRepository: SessionSharedRepository,
        ): AppStart {
            return AppStart {
                PushRenderer.installed = AskNotifications(
                    askRepository = askRepository,
                    agentRestartRepository = AgentRestartRepositoryImpl(
                        commandSharedRepository = commandSharedRepository,
                    ),
                    sessionSharedRepository = sessionSharedRepository,
                )
            }
        }
    }
}
