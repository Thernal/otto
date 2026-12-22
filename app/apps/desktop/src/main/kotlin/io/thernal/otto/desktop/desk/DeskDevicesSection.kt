package io.thernal.otto.desktop.desk

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.composables.icons.lucide.FlaskConical
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Monitor
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Smartphone
import com.composables.icons.lucide.Trash2
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis
import io.thernal.otto.core.designsystem.components.button.DsButtonSize
import io.thernal.otto.core.designsystem.components.button.DsIconButton
import io.thernal.otto.core.designsystem.components.button.emphasis.quiet
import io.thernal.otto.core.designsystem.components.button.size.small
import io.thernal.otto.core.designsystem.components.devicerow.DsDeviceRow
import io.thernal.otto.core.designsystem.components.sectionheader.DsSectionHeader
import io.thernal.otto.core.designsystem.components.settingrow.DsSettingRow
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/** Devices: every computer and phone of the owner, a press renames one, the bin removes it, Add a device pairs a phone. */
@Composable
internal fun DeskDevicesSection(
    devices: List<DeskDevice>,
    onRename: (DeskDevice) -> Unit,
    onRemove: (DeskDevice) -> Unit,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        DsSectionHeader(title = "Devices")
        devices.forEach { device ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space4),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DsDeviceRow(
                    icon = if (device.kind == DeskDeviceKind.Computer) Lucide.Monitor else Lucide.Smartphone,
                    name = device.name,
                    detail = device.detail,
                    status = device.status,
                    isOnline = device.isOnline,
                    mark = device.mark,
                    note = device.note,
                    noteIcon = Lucide.FlaskConical.takeIf { device.note != null },
                    onClick = if (device.canRename) ({ onRename(device) }) else null,
                    modifier = Modifier.weight(1f),
                )
                if (device.canRename) {
                    DsIconButton(
                        icon = Lucide.Pencil,
                        contentDescription = "Rename ${device.name}",
                        onClick = { onRename(device) },
                        emphasis = DsButtonEmphasis.quiet,
                        size = DsButtonSize.small,
                    )
                }
                if (device.canRemove) {
                    DsIconButton(
                        icon = Lucide.Trash2,
                        contentDescription = "Remove ${device.name}",
                        onClick = { onRemove(device) },
                        emphasis = DsButtonEmphasis.quiet,
                        size = DsButtonSize.small,
                    )
                }
            }
        }
        DsSettingRow(icon = Lucide.Plus, title = "Add a device", onClick = onAdd)
    }
}
