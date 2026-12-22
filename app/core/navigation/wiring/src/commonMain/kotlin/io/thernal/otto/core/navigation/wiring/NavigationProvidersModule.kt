package io.thernal.otto.core.navigation.wiring

import androidx.compose.runtime.ProvidedValue
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.IntoSet
import dev.zacsweers.metro.Multibinds
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.SingleIn
import io.thernal.otto.core.navigation.api.domain.DeepLinkBase
import io.thernal.otto.core.navigation.api.presentation.argument.ArgumentPruner
import io.thernal.otto.core.navigation.api.presentation.argument.LocalNavigationArguments
import io.thernal.otto.core.navigation.api.presentation.argument.NavigationArguments
import io.thernal.otto.core.navigation.api.presentation.back.BackDispatcher
import io.thernal.otto.core.navigation.api.presentation.deeplink.DeepLinkDispatcher
import io.thernal.otto.core.navigation.api.presentation.deeplink.DeepLinkHandler
import io.thernal.otto.core.navigation.api.presentation.guard.NavigationGuard
import io.thernal.otto.core.navigation.api.presentation.guard.NavigationGuardRunner
import io.thernal.otto.core.navigation.api.presentation.host.LocalNavigationHostRenderer
import io.thernal.otto.core.navigation.api.presentation.host.NavigationHostRenderer
import io.thernal.otto.core.navigation.api.presentation.log.NavigationEvent
import io.thernal.otto.core.navigation.api.presentation.log.NavigationEventSink
import io.thernal.otto.core.navigation.api.presentation.result.LocalNavigationResults
import io.thernal.otto.core.navigation.api.presentation.result.NavigationResults
import io.thernal.otto.core.navigation.impl.data.RuntimeDeepLinkBridge
import io.thernal.otto.core.navigation.impl.domain.argument.NavigationArgumentsImpl
import io.thernal.otto.core.navigation.impl.domain.back.BackDispatcherImpl
import io.thernal.otto.core.navigation.impl.domain.deeplink.DeepLinkDispatcherImpl
import io.thernal.otto.core.navigation.impl.domain.guard.NavigationGuardRunnerImpl
import io.thernal.otto.core.navigation.impl.domain.result.NavigationResultsImpl
import io.thernal.otto.core.navigation.impl.presentation.host.NavigationHostRendererImpl

/**
 * Provides the navigation capability to an application graph — a worked example rather than a fixed
 * part of the kit, since `api` and `impl` name no injection framework. `Navigator` is deliberately
 * **not** provided: the host builds one per host, so a graph binding would point at nothing. The
 * aliases these instances are bound under are in [NavigationBindingsModule].
 */
@BindingContainer
@ContributesTo(AppScope::class)
interface NavigationProvidersModule {
    /** Features contribute `@IntoSet`; an app with none still resolves the empty set. */
    @Multibinds(allowEmpty = true)
    val deepLinkHandlers: Set<DeepLinkHandler>

    /**
     * The app schemes and web origins the application's links start with. A link matching none
     * resolves to `NotFound`; handlers with no base at all fail when the dispatcher is built.
     */
    @Multibinds(allowEmpty = true)
    val deepLinkBases: Set<DeepLinkBase>

    /** Features contribute `@IntoSet`; an app with none still resolves the empty set. */
    @Multibinds(allowEmpty = true)
    val navigationGuards: Set<NavigationGuard>

    /**
     * Observers of [NavigationEvent]. A multibinding, so a debug console, an analytics tracker and a
     * test recorder can all have the stream without displacing each other.
     */
    @Multibinds(allowEmpty = true)
    val navigationEventSinks: Set<NavigationEventSink>

    companion object {
        @Provides
        @SingleIn(AppScope::class)
        fun provideBackDispatcher(): BackDispatcher {
            return BackDispatcherImpl()
        }

        @Provides
        @SingleIn(AppScope::class)
        fun provideNavigationResults(): NavigationResults {
            return NavigationResultsImpl()
        }

        @Provides
        @SingleIn(AppScope::class)
        fun provideNavigationArgumentsImpl(): NavigationArgumentsImpl {
            return NavigationArgumentsImpl()
        }

        @Provides
        @SingleIn(AppScope::class)
        fun provideNavigationGuardRunner(guards: Set<NavigationGuard>): NavigationGuardRunner {
            return NavigationGuardRunnerImpl(guards.toList())
        }

        @Provides
        @SingleIn(AppScope::class)
        fun provideDeepLinkDispatcher(
            handlers: Set<DeepLinkHandler>,
            bases: Set<DeepLinkBase>,
        ): DeepLinkDispatcher {
            return DeepLinkDispatcherImpl(handlers = handlers, bases = bases)
        }

        @Provides
        @SingleIn(AppScope::class)
        fun provideRuntimeDeepLinkBridge(): RuntimeDeepLinkBridge {
            return RuntimeDeepLinkBridge()
        }

        @Provides
        @SingleIn(AppScope::class)
        fun provideNavigationEventSink(sinks: Set<NavigationEventSink>): NavigationEventSink {
            if (sinks.isEmpty()) {
                return NavigationEventSink.NoOp
            }
            return NavigationEventSink { event -> sinks.forEach { sink -> sink.emit(event) } }
        }

        @Provides
        @SingleIn(AppScope::class)
        fun provideNavigationHostRenderer(
            guardRunner: NavigationGuardRunner,
            backDispatcher: BackDispatcher,
            argumentPruner: ArgumentPruner,
            events: NavigationEventSink,
        ): NavigationHostRenderer {
            return NavigationHostRendererImpl(
                guardRunner = guardRunner,
                backDispatcher = backDispatcher,
                argumentPruner = argumentPruner,
                events = events,
            )
        }

        /**
         * Contributed into the graph's `Set<ProvidedValue<*>>`, so a composition root installs every
         * feature's composition locals in one `CompositionLocalProvider` without naming any of them.
         */
        @Provides
        @IntoSet
        fun provideNavigationHostRendererValue(renderer: NavigationHostRenderer): ProvidedValue<*> {
            return LocalNavigationHostRenderer provides renderer
        }

        @Provides
        @IntoSet
        fun provideNavigationResultsValue(results: NavigationResults): ProvidedValue<*> {
            return LocalNavigationResults provides results
        }

        @Provides
        @IntoSet
        fun provideNavigationArgumentsValue(arguments: NavigationArguments): ProvidedValue<*> {
            return LocalNavigationArguments provides arguments
        }
    }
}
