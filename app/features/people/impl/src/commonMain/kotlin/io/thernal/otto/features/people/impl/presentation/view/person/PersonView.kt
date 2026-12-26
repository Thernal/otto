package io.thernal.otto.features.people.impl.presentation.view.person

import androidx.compose.runtime.Composable
import com.composables.icons.lucide.Check
import io.thernal.otto.core.designsystem.overlay.api.domain.snackbar.SnackbarKind
import io.thernal.otto.core.designsystem.overlay.api.domain.snackbar.SnackbarMessage
import io.thernal.otto.core.designsystem.overlay.api.presentation.snackbar.LocalSnackbarManager
import io.thernal.otto.core.navigation.api.presentation.navigator.LocalNavigator
import io.thernal.otto.core.presentation.api.compose.effect.CollectEffects
import io.thernal.otto.core.presentation.api.compose.state.collectAsState
import io.thernal.otto.core.presentation.api.string.LocalStringLookup
import io.thernal.otto.core.presentation.api.string.load
import io.thernal.otto.core.presentation.api.viewmodel.creation.createAssistedViewModel
import io.thernal.otto.features.commands.api.presentation.check.rememberUserCheck
import io.thernal.otto.features.people.api.presentation.navigation.PeopleSharedRoute
import io.thernal.otto.features.people.impl.presentation.view.person.contract.PersonEffect
import io.thernal.otto.features.people.impl.presentation.view.person.contract.PersonIntent
import org.jetbrains.compose.resources.getString
import otto.features.people.impl.generated.resources.Res
import otto.features.people.impl.generated.resources.people_add_check
import otto.features.people.impl.generated.resources.people_match_text

@Composable
internal fun PersonView(route: PeopleSharedRoute.OfPerson) {
    val viewModel = createAssistedViewModel<PersonViewModel, PersonViewModel.Factory> { create(route = route) }
    val store = viewModel.store
    val navigator = LocalNavigator.current
    val snackbarManager = LocalSnackbarManager.current
    val lookup = LocalStringLookup.current
    val userCheck = rememberUserCheck()

    store.CollectEffects { effect ->
        when (effect) {
            is PersonEffect.Message -> snackbarManager.show(
                SnackbarMessage(text = effect.text.load(lookup), kind = SnackbarKind.Error),
            )

            is PersonEffect.Check -> {
                val isConfirmed = userCheck.confirm(
                    title = getString(Res.string.people_add_check, effect.person.name),
                    subtitle = getString(Res.string.people_match_text),
                )
                if (isConfirmed) {
                    store.postIntent(PersonIntent.Confirmed(person = effect.person))
                }
            }

            PersonEffect.Gone -> navigator.popBack()
        }
    }

    PersonContent(
        state = store.collectAsState(),
        onIntent = { intent -> store.postIntent(intent) },
        onRequest = { requestId -> navigator.push(PeopleSharedRoute.Request(requestId = requestId)) },
        onBack = { navigator.popBack() },
    )
}
