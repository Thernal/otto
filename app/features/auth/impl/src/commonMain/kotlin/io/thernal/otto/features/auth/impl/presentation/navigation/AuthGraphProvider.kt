package io.thernal.otto.features.auth.impl.presentation.navigation

import io.thernal.otto.features.auth.impl.presentation.view.notify.NotifyView
import io.thernal.otto.features.auth.impl.presentation.view.pair.PairView
import io.thernal.otto.features.auth.impl.presentation.view.pending.AuthPendingView
import io.thernal.otto.features.auth.impl.presentation.view.signin.SignInView
import io.thernal.otto.features.auth.api.presentation.navigation.AuthSharedRoute
import androidx.navigation3.runtime.EntryProviderScope
import io.thernal.otto.core.navigation.api.presentation.host.navEntry
import io.thernal.otto.core.navigation.api.presentation.model.Route
import io.thernal.otto.core.navigation.api.presentation.navigator.NavigationGraphProvider

class AuthGraphProvider : NavigationGraphProvider {
    override fun EntryProviderScope<Route>.provide() {
        navEntry<AuthRoute.SignIn> { SignInView() }
        navEntry<AuthRoute.Pair> { PairView() }
        navEntry<AuthRoute.Notify> { NotifyView() }
        navEntry<AuthRoute.Pending> { AuthPendingView() }
        navEntry<AuthSharedRoute.PairAgain> { PairView(isAgain = true) }
    }
}
