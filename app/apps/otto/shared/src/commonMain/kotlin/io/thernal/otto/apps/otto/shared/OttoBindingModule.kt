package io.thernal.otto.apps.otto.shared

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.Multibinds
import io.thernal.otto.core.navigation.api.presentation.navigator.NavigationGraphProvider
import io.thernal.otto.core.platform.api.domain.AppStart
import io.thernal.otto.core.platform.api.domain.AppWork

/**
 * The app's multibindings, which every feature's wiring adds into: the screens (nav-kit leaves the set to the
 * app), the set-up at the process's start and the work that lasts the process.
 */
@BindingContainer
@ContributesTo(AppScope::class)
interface OttoBindingModule {
    @Multibinds(allowEmpty = true)
    val graphProviders: Set<NavigationGraphProvider>

    @Multibinds(allowEmpty = true)
    val appStarts: Set<AppStart>

    @Multibinds(allowEmpty = true)
    val appWork: Set<AppWork>
}
