package io.thernal.otto.features.people.impl.presentation.view.answer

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
import io.thernal.otto.features.people.impl.presentation.view.answer.contract.AnswerEffect
import io.thernal.otto.features.people.impl.presentation.view.answer.contract.AnswerIntent
import io.thernal.otto.features.sessions.api.presentation.navigation.SessionSharedRoute
import org.jetbrains.compose.resources.getString
import otto.features.people.impl.generated.resources.Res
import otto.features.people.impl.generated.resources.people_allow_check

@Composable
internal fun AnswerView(route: PeopleSharedRoute.Request) {
    val viewModel = createAssistedViewModel<AnswerViewModel, AnswerViewModel.Factory> { create(route = route) }
    val store = viewModel.store
    val navigator = LocalNavigator.current
    val snackbarManager = LocalSnackbarManager.current
    val lookup = LocalStringLookup.current
    val userCheck = rememberUserCheck()

    store.CollectEffects { effect ->
        when (effect) {
            is AnswerEffect.Message -> snackbarManager.show(
                SnackbarMessage(text = effect.text.load(lookup), kind = SnackbarKind.Error),
            )

            is AnswerEffect.Check -> {
                val isConfirmed = userCheck.confirm(
                    title = getString(Res.string.people_allow_check, effect.request.command),
                    subtitle = effect.request.person,
                )
                if (isConfirmed) {
                    store.postIntent(AnswerIntent.Confirmed(request = effect.request, answer = effect.answer))
                }
            }

            AnswerEffect.Answered -> navigator.popBack()
        }
    }

    AnswerContent(
        state = store.collectAsState(),
        onIntent = { intent -> store.postIntent(intent) },
        onAgent = { macId, sessionId -> navigator.push(SessionSharedRoute(macId = macId, sessionId = sessionId)) },
        onBack = { navigator.popBack() },
    )
}
