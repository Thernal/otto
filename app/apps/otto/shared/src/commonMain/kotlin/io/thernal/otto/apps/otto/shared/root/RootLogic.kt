package io.thernal.otto.apps.otto.shared.root

import io.thernal.otto.apps.otto.shared.root.contract.RootIntent
import io.thernal.otto.apps.otto.shared.root.contract.RootState
import io.thernal.otto.core.navigation.api.presentation.deeplink.DeepLinkDispatcher
import io.thernal.otto.core.navigation.api.presentation.deeplink.DeepLinkEvents
import io.thernal.otto.core.navigation.api.presentation.deeplink.DeepLinkOutcome
import io.thernal.otto.core.presentation.api.logic.Logic
import io.thernal.otto.core.presentation.api.store.scope.StoreScope
import io.thernal.otto.core.presentation.api.store.scope.launch
import io.thernal.otto.core.presentation.api.store.scope.setState
import kotlinx.collections.immutable.toImmutableList

/** The root stack; a link that resolves to a stack — a notification's tap — becomes it, and the host guards it. */
internal class RootLogic(
    private val deepLinkEvents: DeepLinkEvents,
    private val deepLinkDispatcher: DeepLinkDispatcher,
) : Logic<RootState, RootIntent, Nothing> {
    private typealias Scope = StoreScope<RootState, Nothing>

    override fun Scope.onStart() {
        launch {
            deepLinkEvents.links.collect { link ->
                val outcome = deepLinkDispatcher.dispatch(raw = link.uri, source = link.source)
                if (outcome is DeepLinkOutcome.Navigate) {
                    setState { copy(backStack = outcome.routes.toImmutableList()) }
                }
            }
        }
    }

    override fun Scope.onIntent(intent: RootIntent) {
        when (intent) {
            is RootIntent.ChangeBackStack -> setState { copy(backStack = intent.backStack) }
        }
    }
}
