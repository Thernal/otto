package io.thernal.otto.apps.otto.shared.root

import androidx.lifecycle.ViewModel
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import io.thernal.otto.apps.otto.shared.root.contract.RootIntent
import io.thernal.otto.apps.otto.shared.root.contract.RootState
import io.thernal.otto.core.navigation.api.presentation.deeplink.DeepLinkDispatcher
import io.thernal.otto.core.navigation.api.presentation.deeplink.DeepLinkEvents
import io.thernal.otto.core.presentation.api.store.StoreFactory
import io.thernal.otto.core.presentation.api.store.StoreOwner
import io.thernal.otto.core.presentation.api.store.store

/** Owns the root back stack, so it survives an activity recreation. */
@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class, binding = binding<ViewModel>())
class RootViewModel(
    storeFactory: StoreFactory,
    deepLinkEvents: DeepLinkEvents,
    deepLinkDispatcher: DeepLinkDispatcher,
) : ViewModel(),
    StoreOwner<RootState, RootIntent, Nothing> {
    override val store = store(
        factory = storeFactory,
        initialState = RootState(),
        logic = RootLogic(deepLinkEvents = deepLinkEvents, deepLinkDispatcher = deepLinkDispatcher),
    )
}
