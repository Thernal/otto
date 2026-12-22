package io.thernal.otto.core.console

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.IntoSet
import dev.zacsweers.metro.Provides
import io.thernal.otto.core.navigation.api.presentation.log.NavigationEventSink
import io.thernal.otto.core.presentation.api.store.observer.StoreObserver

@BindingContainer
@ContributesTo(AppScope::class)
interface ConsoleProvidersModule {
    companion object {
        @Provides
        @IntoSet
        fun provideConsoleStoreObserver(): StoreObserver {
            return ConsoleStoreObserver()
        }

        @Provides
        @IntoSet
        fun provideConsoleNavigationEventSink(): NavigationEventSink {
            return ConsoleNavigationEventSink()
        }
    }
}
