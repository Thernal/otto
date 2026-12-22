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
import otto.features.settings.impl.generated.resources.Res
import otto.features.settings.impl.generated.resources.settings_sign_out
import otto.features.settings.impl.generated.resources.settings_title
import com.composables.icons.lucide.LogOut
import com.composables.icons.lucide.Lucide
import io.thernal.otto.core.designsystem.components.appbar.DsAppBar
import io.thernal.otto.core.designsystem.components.page.DsPage
import io.thernal.otto.core.designsystem.components.settingrow.DsSettingRow
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import io.thernal.otto.features.settings.impl.presentation.view.settings.components.AppearanceSection
import io.thernal.otto.features.settings.impl.presentation.view.settings.components.DevicesSection
import io.thernal.otto.features.settings.impl.presentation.view.settings.components.RemoveDialog
import io.thernal.otto.features.settings.impl.presentation.view.settings.components.RenameDialog
import io.thernal.otto.features.settings.impl.presentation.view.settings.components.SoundSection
import io.thernal.otto.features.settings.impl.presentation.view.settings.contract.SettingsIntent
import io.thernal.otto.features.settings.impl.presentation.view.settings.contract.SettingsState
import org.jetbrains.compose.resources.stringResource

/** The three things Settings keeps — Appearance, Sound, Devices — and, under them, signing out of this phone. */
@Composable
internal fun SettingsContent(
    state: State<SettingsState>,
    onIntent: (SettingsIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val screen = state.value
    val space = DsTheme.space

    DsPage(modifier = modifier) {
        Column(modifier = Modifier.fillMaxSize()) {
            DsAppBar {
                DsText(
                    text = stringResource(Res.string.settings_title),
                    modifier = Modifier.weight(1f),
                    style = DsTheme.typography.heading,
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = space.gutter, vertical = space.space8),
                verticalArrangement = Arrangement.spacedBy(space.space24),
            ) {
                AppearanceSection(
                    theme = screen.theme,
                    isHueOpen = screen.isHueOpen,
                    onMode = { mode -> onIntent(SettingsIntent.SetMode(mode)) },
                    onAccent = { hue -> onIntent(SettingsIntent.SetAccent(hue)) },
                    onHue = { hue -> onIntent(SettingsIntent.SetHue(hue)) },
                    onCustom = { onIntent(SettingsIntent.OpenHue) },
                )
                SoundSection(
                    sound = screen.sound,
                    onInput = { input -> onIntent(SettingsIntent.SetInput(input)) },
                    onLanguage = { tag -> onIntent(SettingsIntent.SetLanguage(tag)) },
                    onVoice = { voice -> onIntent(SettingsIntent.SetVoice(voice)) },
                )
                DevicesSection(
                    devices = screen.devices,
                    onRename = { id -> onIntent(SettingsIntent.StartRename(id)) },
                    onRemove = { id -> onIntent(SettingsIntent.AskRemove(id)) },
                    onAdd = { onIntent(SettingsIntent.AddDevice) },
                )
                DsSettingRow(
                    icon = Lucide.LogOut,
                    title = stringResource(Res.string.settings_sign_out),
                    onClick = { onIntent(SettingsIntent.SignOut) },
                )
            }
        }
    }
    RenameDialog(
        draft = screen.rename,
        onChange = { text -> onIntent(SettingsIntent.ChangeName(text)) },
        onSave = { onIntent(SettingsIntent.SubmitName) },
        onCancel = { onIntent(SettingsIntent.CancelRename) },
    )
    RemoveDialog(
        name = screen.removal?.device?.name,
        onConfirm = { onIntent(SettingsIntent.ConfirmRemove) },
        onDismiss = { onIntent(SettingsIntent.CancelRemove) },
    )
}

@DsPreview
@Composable
private fun Preview() {
    SettingsContent(
        state = rememberUpdatedState(SettingsState()),
        onIntent = {},
    )
}
