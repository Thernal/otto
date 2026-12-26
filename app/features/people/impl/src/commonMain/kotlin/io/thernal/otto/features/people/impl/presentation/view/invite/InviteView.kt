package io.thernal.otto.features.people.impl.presentation.view.invite

import androidx.compose.runtime.Composable
import io.thernal.otto.core.navigation.api.presentation.navigator.LocalNavigator
import io.thernal.otto.core.presentation.api.compose.effect.CollectEffects
import io.thernal.otto.core.presentation.api.compose.state.collectAsState
import io.thernal.otto.core.presentation.api.viewmodel.creation.createViewModel
import io.thernal.otto.features.people.api.presentation.navigation.PeopleSharedRoute
import io.thernal.otto.features.people.impl.presentation.view.invite.contract.InviteEffect
import io.thernal.otto.features.people.impl.presentation.view.invite.share.rememberLinkSharer

@Composable
internal fun InviteView() {
    val viewModel = createViewModel<InviteViewModel>()
    val store = viewModel.store
    val navigator = LocalNavigator.current
    val linkSharer = rememberLinkSharer()

    store.CollectEffects { effect ->
        when (effect) {
            is InviteEffect.Claimed -> navigator.replace(PeopleSharedRoute.OfPerson(personId = effect.personId))
        }
    }

    InviteContent(
        state = store.collectAsState(),
        onIntent = { intent -> store.postIntent(intent) },
        onShare = { url -> linkSharer.share(url) },
        onBack = { navigator.popBack() },
    )
}
