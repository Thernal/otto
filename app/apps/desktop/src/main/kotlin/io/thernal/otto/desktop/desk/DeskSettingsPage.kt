package io.thernal.otto.desktop.desk

import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import io.thernal.otto.core.designsystem.components.listrow.DsListRow
import io.thernal.otto.core.designsystem.components.sectionheader.DsSectionHeader

/**
 * Settings: Appearance, Sound and Devices, then [deskAboutSection] and the [extraSections] a later step adds (Layout).
 * Renaming, removing and pairing open their dialogs here.
 */
@Composable
internal fun DeskSettingsPage(
    desk: DeskState,
    modifier: Modifier = Modifier,
    actions: DeskSettingsActions = DeskSettingsActions(),
    extraSections: List<DeskSettingsSection> = emptyList(),
) {
    var renaming by remember { mutableStateOf<DeskDevice?>(null) }
    var removing by remember { mutableStateOf<DeskDevice?>(null) }
    var isPairing by remember { mutableStateOf(false) }
    DeskPageColumn(modifier, maxWidth = SETTINGS_WIDTH) {
        DeskAppearanceSection(settings = desk.settings, actions = actions)
        DeskSoundSection(settings = desk.settings, actions = actions)
        DeskDevicesSection(
            devices = desk.devices,
            onRename = { renaming = it },
            onRemove = { removing = it },
            onAdd = { isPairing = true },
        )
        (listOf(deskAboutSection(desk)) + extraSections).forEach { section ->
            Column {
                DsSectionHeader(title = section.title)
                section.rows.forEachIndexed { index, row ->
                    DsListRow(
                        title = row.title,
                        text = AnnotatedString(row.text),
                        leadIcon = row.icon,
                        end = row.end,
                        hasRuleAbove = index > 0,
                        onClick = row.onClick,
                    )
                }
            }
        }
    }
    renaming?.let { device ->
        DeskRenameDialog(device = device, onSave = { actions.onRename(device, it) }, onDismiss = { renaming = null })
    }
    removing?.let { device ->
        DeskRemoveDialog(device = device, onConfirm = { actions.onRemove(device) }, onDismiss = { removing = null })
    }
    if (isPairing) {
        DeskPairDialog(pair = actions.onPair, onDismiss = { isPairing = false })
    }
}

/** The design's Settings column, centred in the page. */
private val SETTINGS_WIDTH = 640.dp
