package io.thernal.otto.features.settings.impl.presentation.view.settings

import androidx.compose.runtime.Composable
import io.thernal.otto.core.designsystem.overlay.api.domain.snackbar.SnackbarKind
import io.thernal.otto.core.designsystem.overlay.api.domain.snackbar.SnackbarMessage
import io.thernal.otto.core.designsystem.overlay.api.presentation.snackbar.LocalSnackbarManager
import io.thernal.otto.core.navigation.api.presentation.navigator.LocalNavigator
import io.thernal.otto.core.navigation.api.presentation.result.NavigationResultEffect
import io.thernal.otto.core.presentation.api.compose.effect.CollectEffects
import io.thernal.otto.core.presentation.api.compose.state.collectAsState
import io.thernal.otto.core.presentation.api.string.LocalStringLookup
import io.thernal.otto.core.presentation.api.string.load
import io.thernal.otto.core.presentation.api.viewmodel.creation.createViewModel
import io.thernal.otto.features.auth.api.presentation.navigation.AuthSharedResults
import io.thernal.otto.features.auth.api.presentation.navigation.AuthSharedRoute
import io.thernal.otto.features.commands.api.presentation.check.rememberUserCheck
import io.thernal.otto.features.people.api.presentation.navigation.PeopleSharedRoute
import io.thernal.otto.features.settings.impl.presentation.view.settings.contract.SettingsEffect
import io.thernal.otto.features.settings.impl.presentation.view.settings.contract.SettingsIntent
import org.jetbrains.compose.resources.getString
import otto.features.settings.impl.generated.resources.Res
import otto.features.settings.impl.generated.resources.settings_add_desktop_subtitle
import otto.features.settings.impl.generated.resources.settings_add_desktop_title

@Composable
internal fun SettingsView() {
    val viewModel = createViewModel<SettingsViewModel>()
    val store = viewModel.store
    val navigator = LocalNavigator.current
    val snackbarManager = LocalSnackbarManager.current
    val lookup = LocalStringLookup.current
    val userCheck = rememberUserCheck()

    store.CollectEffects { effect ->
        when (effect) {
            is SettingsEffect.Message -> snackbarManager.show(
                SnackbarMessage(
                    text = effect.text.load(lookup),
                    kind = if (effect.isError) {
                        SnackbarKind.Error
                    } else {
                        SnackbarKind.Info
                    },
                ),
            )

            SettingsEffect.OpenPairing -> navigator.push(AuthSharedRoute.PairAgain)

            is SettingsEffect.OpenJoin -> navigator.push(PeopleSharedRoute.Join(link = effect.link))

            is SettingsEffect.ConfirmAddDesktop -> {
                val isConfirmed = userCheck.confirm(
                    title = getString(Res.string.settings_add_desktop_title, effect.link.name),
                    subtitle = getString(Res.string.settings_add_desktop_subtitle),
                )
                if (isConfirmed) {
                    store.postIntent(SettingsIntent.AddDesktop(link = effect.link))
                }
            }
        }
    }

    // The pairing screen's camera read a desktop's QR: the link comes back here, where the devices are.
    NavigationResultEffect(
        key = AuthSharedResults.AddDeviceLink,
    ) { link -> store.postIntent(SettingsIntent.ReadAddLink(link)) }

    SettingsContent(
        state = store.collectAsState(),
        onIntent = { intent -> store.postIntent(intent) },
        onPerson = { personId -> navigator.push(PeopleSharedRoute.OfPerson(personId = personId)) },
        onAddPerson = { navigator.push(PeopleSharedRoute.Invite) },
    )
}
