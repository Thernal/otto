package io.thernal.otto.desktop.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Monitor
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.Smartphone
import com.composables.icons.lucide.Trash2
import io.thernal.otto.core.daemon.PairEvent
import io.thernal.otto.core.designsystem.components.ot.OtBar
import io.thernal.otto.core.designsystem.components.ot.OtBarTitle
import io.thernal.otto.core.designsystem.components.ot.OtButton
import io.thernal.otto.core.designsystem.components.ot.OtEmphasis
import io.thernal.otto.core.designsystem.components.ot.OtIcon
import io.thernal.otto.core.designsystem.components.ot.OtIconButton
import io.thernal.otto.core.designsystem.components.ot.OtRename
import io.thernal.otto.core.designsystem.components.ot.OtRow
import io.thernal.otto.core.designsystem.components.ot.otDialogStyle
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.core.designsystem.overlay.api.presentation.dialog.OverlayDialog
import io.thernal.otto.desktop.Outcome
import io.thernal.otto.desktop.desk.DeskDevice
import io.thernal.otto.desktop.desk.DeskDeviceKind
import io.thernal.otto.desktop.desk.DeskPairPanel
import io.thernal.otto.desktop.settings.ThemeChoice
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch

/** What Settings asks of the app: the theme kept, or a device changed through the daemon (how it ended is the result). */
class SettingsActions(
    val onTheme: (ThemeChoice) -> Unit = {},
    val onRename: suspend (DeskDevice, String) -> Outcome = { _, _ -> Outcome.Done },
    val onRemove: suspend (DeskDevice) -> Outcome = { Outcome.Done },
    /** Opens a pairing for a phone to claim. */
    val onPair: () -> Flow<PairEvent> = { emptyFlow() },
)

/** Settings: the theme, the owner's computers and phones, a phone's pairing, the version. */
@Composable
fun SettingsPage(
    state: HomeState,
    theme: ThemeChoice,
    devices: List<DeskDevice>,
    actions: SettingsActions,
    modifier: Modifier = Modifier,
) {
    var isPairing by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<DeskDevice?>(null) }
    val scope = rememberCoroutineScope()
    Column(modifier.fillMaxSize()) {
        OtBar {
            OtBarTitle("Settings")
            Spacer(Modifier.weight(1f))
            StatsKey(state)
        }
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(OtSpace.s24)
                .widthIn(max = PAGE_WIDTH)
                .align(Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(OtSpace.s32),
        ) {
            Part("Theme") {
                Row(horizontalArrangement = Arrangement.spacedBy(OtSpace.s8)) {
                    ThemeChoice.entries.forEach { choice ->
                        OtButton(
                            choice.name,
                            onClick = { actions.onTheme(choice) },
                            emphasis = if (choice == theme) OtEmphasis.Primary else OtEmphasis.Secondary,
                        )
                    }
                }
            }
            Part("Computers and phones") {
                devices.forEach { device ->
                    DeviceLine(
                        device = device,
                        state = state,
                        onRename = { name ->
                            scope.launch { (actions.onRename(device, name) as? Outcome.Failed)?.let { state.say("Not renamed: ${it.reason}") } }
                        },
                        onRemove = { removing = device },
                    )
                }
                if (isPairing) {
                    DeskPairPanel(pair = actions.onPair, modifier = Modifier.fillMaxWidth().padding(vertical = OtSpace.s16))
                }
                OtButton(
                    if (isPairing) "Close the code" else "Pair a phone",
                    onClick = { isPairing = !isPairing },
                    modifier = Modifier.padding(top = OtSpace.s8),
                )
            }
            Part("About") {
                Said("Version ${System.getProperty(APP_VERSION_PROPERTY) ?: "of a development build"}")
                Said("Closing the window keeps Otto running: its icon opens it again.")
            }
        }
    }
    removing?.let { device ->
        RemoveDialog(device, onCancel = { removing = null }) {
            removing = null
            scope.launch {
                when (val outcome = actions.onRemove(device)) {
                    Outcome.Done -> state.say("${device.name} is removed")
                    is Outcome.Failed -> state.say("Not removed: ${outcome.reason}")
                }
            }
        }
    }
}

@Composable
private fun Part(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        BasicText(title, style = OtTheme.type.lead.copy(color = OtTheme.colors.content01), modifier = Modifier.padding(bottom = OtSpace.s8))
        content()
    }
}

@Composable
private fun Said(text: String) {
    BasicText(text, style = OtTheme.type.body.copy(color = OtTheme.colors.content03), modifier = Modifier.padding(vertical = OtSpace.s2))
}

/** A computer or a phone: what it is and when it was heard; its name is written in place. */
@Composable
private fun DeviceLine(device: DeskDevice, state: HomeState, onRename: (String) -> Unit, onRemove: () -> Unit) {
    val name = "d:" + device.id
    OtRow(
        title = device.name,
        onClick = null,
        line = listOfNotNull(device.mark, device.detail.ifBlank { null }, device.status, device.note).joinToString(" · "),
        lead = { OtIcon(if (device.kind == DeskDeviceKind.Computer) Lucide.Monitor else Lucide.Smartphone) },
        isStale = !device.isOnline,
        rename = if (state.editing == HomeEdit(name)) {
            OtRename(
                onDone = { typed ->
                    state.editing = null
                    if (typed.isNotBlank() && typed.trim() != device.name) onRename(typed.trim())
                },
                onCancel = { state.editing = null },
            )
        } else {
            null
        },
        end = {
            if (device.canRename) OtIconButton(Lucide.Pencil, "Rename", onClick = { state.editing = HomeEdit(name) })
            if (device.canRemove) OtIconButton(Lucide.Trash2, "Remove", onClick = onRemove)
        },
    )
}

/** Asks before [device] is removed, and says what happens. */
@Composable
private fun RemoveDialog(device: DeskDevice, onCancel: () -> Unit, onRemove: () -> Unit) {
    OverlayDialog(isVisible = true, onDismissRequest = onCancel, style = otDialogStyle()) {
        Column(Modifier.width(DIALOG_WIDTH).padding(OtSpace.s20), verticalArrangement = Arrangement.spacedBy(OtSpace.s8)) {
            BasicText("Remove ${device.name}?", style = OtTheme.type.lead.copy(color = OtTheme.colors.content01))
            Said(
                if (device.kind == DeskDeviceKind.Phone) {
                    "The phone gets no more from this computer, and has to be paired again to come back."
                } else {
                    "The computer leaves the list; it comes back when its daemon runs again."
                },
            )
            Row(Modifier.fillMaxWidth().padding(top = OtSpace.s12), horizontalArrangement = Arrangement.spacedBy(OtSpace.s8, Alignment.End)) {
                OtButton("Cancel", onClick = onCancel, emphasis = OtEmphasis.Ghost)
                OtButton("Remove", onClick = onRemove, emphasis = OtEmphasis.Primary)
            }
        }
    }
}

private val PAGE_WIDTH = 640.dp
private val DIALOG_WIDTH = 420.dp

/** The version jpackage gives a packaged app's JVM. */
private const val APP_VERSION_PROPERTY = "jpackage.app-version"
