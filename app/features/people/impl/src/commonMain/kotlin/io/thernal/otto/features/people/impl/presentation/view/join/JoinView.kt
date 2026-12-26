package io.thernal.otto.features.people.impl.presentation.view.join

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
import io.thernal.otto.features.people.impl.presentation.view.join.contract.JoinEffect
import io.thernal.otto.features.people.impl.presentation.view.join.contract.JoinIntent
import org.jetbrains.compose.resources.getString
import otto.features.people.impl.generated.resources.Res
import otto.features.people.impl.generated.resources.people_join
import otto.features.people.impl.generated.resources.people_join_text

@Composable
internal fun JoinView(route: PeopleSharedRoute.Join) {
    val viewModel = createAssistedViewModel<JoinViewModel, JoinViewModel.Factory> { create(route = route) }
    val store = viewModel.store
    val navigator = LocalNavigator.current
    val snackbarManager = LocalSnackbarManager.current
    val lookup = LocalStringLookup.current
    val userCheck = rememberUserCheck()

    store.CollectEffects { effect ->
        when (effect) {
            is JoinEffect.Message -> snackbarManager.show(
                SnackbarMessage(text = effect.text.load(lookup), kind = SnackbarKind.Error),
            )

            JoinEffect.Check -> {
                val isConfirmed = userCheck.confirm(
                    title = getString(Res.string.people_join),
                    subtitle = getString(Res.string.people_join_text),
                )
                if (isConfirmed) {
                    store.postIntent(JoinIntent.Confirmed)
                }
            }
        }
    }

    JoinContent(
        state = store.collectAsState(),
        onIntent = { intent -> store.postIntent(intent) },
        onBack = { navigator.popBack() },
    )
}
