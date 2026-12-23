package io.thernal.otto.features.settings.impl.presentation.view.settings.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntOffset
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Monitor
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Smartphone
import com.composables.icons.lucide.Trash2
import io.thernal.otto.core.designsystem.components.ot.OtGroup
import io.thernal.otto.core.designsystem.components.ot.OtGroupRow
import io.thernal.otto.core.designsystem.components.ot.OtMenu
import io.thernal.otto.core.designsystem.components.ot.OtMenuItem
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.features.otto.api.domain.model.OttoSharedLocal
import io.thernal.otto.features.settings.impl.domain.model.Device
import io.thernal.otto.features.settings.impl.domain.model.DeviceKind
import io.thernal.otto.features.settings.impl.domain.model.DevicePlatform
import io.thernal.otto.features.settings.impl.presentation.view.settings.model.DeviceItem
import io.thernal.otto.features.settings.impl.presentation.view.settings.model.DeviceSeen
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import org.jetbrains.compose.resources.stringResource
import otto.features.settings.impl.generated.resources.Res
import otto.features.settings.impl.generated.resources.settings_add_device
import otto.features.settings.impl.generated.resources.settings_computers
import otto.features.settings.impl.generated.resources.settings_detail
import otto.features.settings.impl.generated.resources.settings_device_days
import otto.features.settings.impl.generated.resources.settings_device_hours
import otto.features.settings.impl.generated.resources.settings_device_local_otto
import otto.features.settings.impl.generated.resources.settings_device_minutes
import otto.features.settings.impl.generated.resources.settings_device_online
import otto.features.settings.impl.generated.resources.settings_device_otto_here
import otto.features.settings.impl.generated.resources.settings_device_test_phone
import otto.features.settings.impl.generated.resources.settings_device_this_phone
import otto.features.settings.impl.generated.resources.settings_local_otto_idle
import otto.features.settings.impl.generated.resources.settings_local_otto_starting
import otto.features.settings.impl.generated.resources.settings_local_otto_stopped
import otto.features.settings.impl.generated.resources.settings_local_otto_waiting
import otto.features.settings.impl.generated.resources.settings_local_otto_working
import otto.features.settings.impl.generated.resources.settings_phones
import otto.features.settings.impl.generated.resources.settings_platform_android
import otto.features.settings.impl.generated.resources.settings_platform_desktop
import otto.features.settings.impl.generated.resources.settings_platform_ios
import otto.features.settings.impl.generated.resources.settings_platform_linux
import otto.features.settings.impl.generated.resources.settings_platform_macos
import otto.features.settings.impl.generated.resources.settings_platform_windows
import otto.features.settings.impl.generated.resources.settings_remove
import otto.features.settings.impl.generated.resources.settings_rename_title

/** A local Otto's state, the word its row shows: its chat stays on its computer, so nothing more is known here. */
@Composable
private fun localOttoText(state: OttoSharedLocal): String {
    return stringResource(
        when (state) {
            OttoSharedLocal.Starting -> Res.string.settings_local_otto_starting
            OttoSharedLocal.Idle -> Res.string.settings_local_otto_idle
            OttoSharedLocal.Working -> Res.string.settings_local_otto_working
            OttoSharedLocal.Waiting -> Res.string.settings_local_otto_waiting
            OttoSharedLocal.Stopped -> Res.string.settings_local_otto_stopped
        },
    )
}

/** The computers, then the phones: a tap on one opens what can be done with it; under them, another is added. */
@Composable
internal fun DevicesSection(
    devices: ImmutableList<DeviceItem>,
    onRename: (String) -> Unit,
    onRemove: (String) -> Unit,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var chosen by remember { mutableStateOf<DeviceItem?>(null) }

    chosen?.let { item ->
        DeviceMenu(
            item = item,
            onRename = { onRename(item.device.id) },
            onRemove = { onRemove(item.device.id) },
            onDismiss = { chosen = null },
        )
    }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(OtSpace.s24)) {
        DeviceKind.entries.forEach { kind ->
            val shown = devices.filter { item -> item.device.kind == kind }
            if (shown.isNotEmpty()) {
                OtGroup(
                    title = stringResource(
                        when (kind) {
                            DeviceKind.Computer -> Res.string.settings_computers
                            DeviceKind.Phone -> Res.string.settings_phones
                        },
                    ),
                ) {
                    shown.forEachIndexed { index, item ->
                        DeviceRow(item = item, isFirst = index == 0, onClick = { chosen = item })
                    }
                }
            }
        }
        OtGroup {
            OtGroupRow(
                title = stringResource(Res.string.settings_add_device),
                icon = Lucide.Plus,
                onClick = onAdd,
                isFirst = true,
                isOpening = true,
            )
        }
    }
}

/** What can be done with a device; removed only what is neither this phone nor a computer that is online. */
@Composable
private fun DeviceMenu(
    item: DeviceItem,
    onRename: () -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    OtMenu(at = IntOffset.Zero, onDismiss = onDismiss, whose = item.device.name) {
        OtMenuItem(
            label = stringResource(Res.string.settings_rename_title),
            onClick = {
                onDismiss()
                onRename()
            },
            icon = Lucide.Pencil,
        )
        if (item.canRemove) {
            OtMenuItem(
                label = stringResource(Res.string.settings_remove),
                onClick = {
                    onDismiss()
                    onRemove()
                },
                icon = Lucide.Trash2,
            )
        }
    }
}

@Composable
private fun DeviceRow(
    item: DeviceItem,
    isFirst: Boolean,
    onClick: () -> Unit,
) {
    val device = item.device
    val isOnline = item.seen == DeviceSeen.Online
    OtGroupRow(
        title = device.name,
        icon = when (device.kind) {
            DeviceKind.Computer -> Lucide.Monitor
            DeviceKind.Phone -> Lucide.Smartphone
        },
        onClick = onClick,
        line = listOfNotNull(
            when {
                device.isThisPhone -> stringResource(Res.string.settings_device_this_phone)

                device.isOttoHere -> stringResource(Res.string.settings_device_otto_here)

                device.localOtto != null -> stringResource(
                    Res.string.settings_device_local_otto,
                    localOttoText(device.localOtto),
                )

                else -> null
            },
            detail(device).takeIf(String::isNotEmpty),
            device.testPhone?.let { phone -> stringResource(Res.string.settings_device_test_phone, phone) },
        )
            .joinToString(separator = " · ")
            .ifEmpty { null },
        value = seenText(item.seen),
        isFirst = isFirst,
        isStale = !isOnline,
        end = {
            if (isOnline) {
                Box(
                    modifier = Modifier
                        .size(OtSpace.s8)
                        .background(color = OtTheme.colors.success, shape = CircleShape),
                )
            }
        },
    )
}

@Composable
private fun detail(device: Device): String {
    val platform = when (device.platform) {
        DevicePlatform.Macos -> stringResource(Res.string.settings_platform_macos)
        DevicePlatform.Linux -> stringResource(Res.string.settings_platform_linux)
        DevicePlatform.Windows -> stringResource(Res.string.settings_platform_windows)
        DevicePlatform.Android -> stringResource(Res.string.settings_platform_android)
        DevicePlatform.Ios -> stringResource(Res.string.settings_platform_ios)
        DevicePlatform.Desktop -> stringResource(Res.string.settings_platform_desktop)
        null -> null
    }
    return if (platform != null && device.detail != null) {
        stringResource(Res.string.settings_detail, platform, device.detail)
    } else {
        platform ?: device.detail.orEmpty()
    }
}

@Composable
private fun seenText(seen: DeviceSeen): String {
    return when (seen) {
        DeviceSeen.Online -> stringResource(Res.string.settings_device_online)
        is DeviceSeen.Minutes -> stringResource(Res.string.settings_device_minutes, seen.count)
        is DeviceSeen.Hours -> stringResource(Res.string.settings_device_hours, seen.count)
        is DeviceSeen.Days -> stringResource(Res.string.settings_device_days, seen.count)
    }
}

@DsPreview
@Composable
private fun Preview() {
    DevicesSection(
        devices = persistentListOf(
            DeviceItem(
                device = Device(
                    id = "m1",
                    kind = DeviceKind.Computer,
                    name = "Quiet Heron",
                    platform = DevicePlatform.Linux,
                    detail = "build-box-01",
                    lastSeenAtMillis = 0,
                    isOttoHere = true,
                ),
                seen = DeviceSeen.Online,
                canRemove = false,
            ),
            DeviceItem(
                device = Device(
                    id = "d1",
                    kind = DeviceKind.Phone,
                    name = "Kitchen phone",
                    platform = DevicePlatform.Android,
                    detail = "Pixel 9",
                    lastSeenAtMillis = 0,
                    isThisPhone = true,
                ),
                seen = DeviceSeen.Hours(3),
                canRemove = false,
            ),
        ),
        onRename = {},
        onRemove = {},
        onAdd = {},
    )
}
