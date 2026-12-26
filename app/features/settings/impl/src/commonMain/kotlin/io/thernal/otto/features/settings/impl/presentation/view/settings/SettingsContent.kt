package io.thernal.otto.features.settings.impl.presentation.view.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import com.composables.icons.lucide.LogOut
import com.composables.icons.lucide.Lucide
import io.thernal.otto.core.designsystem.components.ot.OtAppBar
import io.thernal.otto.core.designsystem.components.ot.OtGroup
import io.thernal.otto.core.designsystem.components.ot.OtGroupRow
import io.thernal.otto.core.designsystem.components.page.DsPage
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.features.settings.impl.presentation.view.settings.components.AppearanceSection
import io.thernal.otto.features.settings.impl.presentation.view.settings.components.Ask
import io.thernal.otto.features.settings.impl.presentation.view.settings.components.AskDialog
import io.thernal.otto.features.settings.impl.presentation.view.settings.components.DevicesSection
import io.thernal.otto.features.settings.impl.presentation.view.settings.components.PeopleSection
import io.thernal.otto.features.settings.impl.presentation.view.settings.components.RenameDialog
import io.thernal.otto.features.settings.impl.presentation.view.settings.contract.SettingsIntent
import io.thernal.otto.features.settings.impl.presentation.view.settings.contract.SettingsState
import org.jetbrains.compose.resources.stringResource
import otto.features.settings.impl.generated.resources.Res
import otto.features.settings.impl.generated.resources.settings_remove
import otto.features.settings.impl.generated.resources.settings_remove_text
import otto.features.settings.impl.generated.resources.settings_remove_title
import otto.features.settings.impl.generated.resources.settings_sign_out
import otto.features.settings.impl.generated.resources.settings_sign_out_text
import otto.features.settings.impl.generated.resources.settings_sign_out_title
import otto.features.settings.impl.generated.resources.settings_title

/** How the phone looks, the owner's computers and phones, and signing out. */
@Composable
internal fun SettingsContent(
    state: State<SettingsState>,
    onIntent: (SettingsIntent) -> Unit,
    onPerson: (personId: String) -> Unit,
    onAddPerson: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val screen = state.value
    DsPage(modifier = modifier) {
        Column(modifier = Modifier.fillMaxSize()) {
            OtAppBar(title = stringResource(Res.string.settings_title))
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(start = OtSpace.s12, end = OtSpace.s12, top = OtSpace.s8, bottom = OtSpace.s24),
                verticalArrangement = Arrangement.spacedBy(OtSpace.s24),
            ) {
                AppearanceSection(mode = screen.theme.mode, onMode = { mode -> onIntent(SettingsIntent.SetMode(mode)) })
                DevicesSection(
                    devices = screen.devices,
                    onRename = { id -> onIntent(SettingsIntent.StartRename(id)) },
                    onRemove = { id -> onIntent(SettingsIntent.AskRemove(id)) },
                    onAdd = { onIntent(SettingsIntent.AddDevice) },
                )
                PeopleSection(people = screen.people, onPerson = onPerson, onAdd = onAddPerson)
                OtGroup {
                    OtGroupRow(
                        title = stringResource(Res.string.settings_sign_out),
                        icon = Lucide.LogOut,
                        onClick = { onIntent(SettingsIntent.AskSignOut) },
                        isFirst = true,
                        isDanger = true,
                    )
                }
            }
        }
    }
    RenameDialog(
        draft = screen.rename,
        onChange = { text -> onIntent(SettingsIntent.ChangeName(text)) },
        onSave = { onIntent(SettingsIntent.SubmitName) },
        onCancel = { onIntent(SettingsIntent.CancelRename) },
    )
    val removed = screen.removal?.device?.name
    AskDialog(
        ask = removed?.let { name ->
            Ask(
                title = stringResource(Res.string.settings_remove_title, name),
                text = stringResource(Res.string.settings_remove_text),
                action = stringResource(Res.string.settings_remove),
            )
        },
        onConfirm = { onIntent(SettingsIntent.ConfirmRemove) },
        onDismiss = { onIntent(SettingsIntent.CancelRemove) },
    )
    AskDialog(
        ask = if (screen.isLeaving) {
            Ask(
                title = stringResource(Res.string.settings_sign_out_title),
                text = stringResource(Res.string.settings_sign_out_text),
                action = stringResource(Res.string.settings_sign_out),
            )
        } else {
            null
        },
        onConfirm = { onIntent(SettingsIntent.SignOut) },
        onDismiss = { onIntent(SettingsIntent.CancelSignOut) },
    )
}

@DsPreview
@Composable
private fun Preview() {
    SettingsContent(state = rememberUpdatedState(SettingsState()), onIntent = {}, onPerson = {}, onAddPerson = {})
}
