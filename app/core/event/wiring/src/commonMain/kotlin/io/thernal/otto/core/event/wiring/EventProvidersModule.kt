package io.thernal.otto.core.event.wiring

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.SingleIn
import io.thernal.otto.core.event.api.domain.EventBus
import io.thernal.otto.core.event.impl.domain.SharedFlowEventBus

/** The one [EventBus] of the app. */
@BindingContainer
@ContributesTo(AppScope::class)
interface EventProvidersModule {
    companion object {
        @Provides
        @SingleIn(AppScope::class)
        fun provideEventBus(): EventBus {
            return SharedFlowEventBus()
        }
    }
}
