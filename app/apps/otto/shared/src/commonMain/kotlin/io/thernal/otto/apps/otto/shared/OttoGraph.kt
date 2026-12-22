package io.thernal.otto.apps.otto.shared

import androidx.compose.runtime.ProvidedValue
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.DependencyGraph
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.createGraphFactory
import dev.zacsweers.metrox.viewmodel.ViewModelGraph
import io.thernal.otto.core.navigation.api.presentation.deeplink.DeepLinkIngress
import io.thernal.otto.core.navigation.api.presentation.navigator.NavigationGraphProvider
import io.thernal.otto.core.platform.api.data.PlatformContext
import io.thernal.otto.core.platform.api.domain.AppStart
import io.thernal.otto.core.platform.api.domain.AppWork
import io.thernal.otto.core.storage.api.data.ThemePreferences

/**
 * The composition root. It knows capabilities only through their `wiring` modules, which contribute
 * to [AppScope]; it never names an `impl` type. Platform state enters through [Factory] alone.
 */
@DependencyGraph(AppScope::class)
interface OttoGraph : ViewModelGraph {
    val providedValues: Set<ProvidedValue<*>>

    val graphProviders: Set<NavigationGraphProvider>

    val appStarts: Set<AppStart>

    val appWork: Set<AppWork>

    val deepLinkIngress: DeepLinkIngress

    val themePreferences: ThemePreferences

    @DependencyGraph.Factory
    fun interface Factory {
        fun create(@Provides platformContext: PlatformContext): OttoGraph
    }
}

/** Create once per process — an Android `Application` property, a top-level lazy on iOS — then `startAppWork`. */
fun createOttoGraph(platformContext: PlatformContext): OttoGraph {
    return createGraphFactory<OttoGraph.Factory>().create(platformContext = platformContext)
}
