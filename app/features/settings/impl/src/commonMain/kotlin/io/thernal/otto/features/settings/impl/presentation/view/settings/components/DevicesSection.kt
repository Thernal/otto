package io.thernal.otto.features.settings.impl.presentation.view.settings.components

import com.composables.icons.lucide.FlaskConical
import otto.features.settings.impl.generated.resources.settings_device_test_phone
import otto.features.settings.impl.generated.resources.settings_device_no_test_phone
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import otto.features.settings.impl.generated.resources.Res
import otto.features.settings.impl.generated.resources.settings_add_device
import otto.features.settings.impl.generated.resources.settings_detail
import otto.features.settings.impl.generated.resources.settings_device_days
import otto.features.settings.impl.generated.resources.settings_device_hours
import otto.features.settings.impl.generated.resources.settings_device_minutes
import otto.features.settings.impl.generated.resources.settings_device_online
import otto.features.settings.impl.generated.resources.settings_device_local_otto
import otto.features.settings.impl.generated.resources.settings_device_otto_here
import otto.features.settings.impl.generated.resources.settings_local_otto_idle
import otto.features.settings.impl.generated.resources.settings_local_otto_starting
import otto.features.settings.impl.generated.resources.settings_local_otto_stopped
import otto.features.settings.impl.generated.resources.settings_local_otto_waiting
import otto.features.settings.impl.generated.resources.settings_local_otto_working
import otto.features.settings.impl.generated.resources.settings_device_this_phone
import otto.features.settings.impl.generated.resources.settings_devices
import otto.features.settings.impl.generated.resources.settings_devices_empty
import otto.features.settings.impl.generated.resources.settings_platform_android
import otto.features.settings.impl.generated.resources.settings_platform_desktop
import otto.features.settings.impl.generated.resources.settings_platform_ios
import otto.features.settings.impl.generated.resources.settings_platform_linux
import otto.features.settings.impl.generated.resources.settings_platform_macos
import otto.features.settings.impl.generated.resources.settings_platform_windows
import otto.features.settings.impl.generated.resources.settings_remove
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Monitor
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
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import io.thernal.otto.features.otto.api.domain.model.OttoSharedLocal
import io.thernal.otto.features.settings.impl.domain.model.Device
import io.thernal.otto.features.settings.impl.domain.model.DeviceKind
import io.thernal.otto.features.settings.impl.domain.model.DevicePlatform
import io.thernal.otto.features.settings.impl.presentation.view.settings.model.DeviceItem
import io.thernal.otto.features.settings.impl.presentation.view.settings.model.DeviceSeen
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import org.jetbrains.compose.resources.stringResource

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

/** Every computer and every phone: tap a row to rename it, the bin removes it; Add a device pairs another. */
@Composable
internal fun DevicesSection(
    devices: ImmutableList<DeviceItem>,
    onRename: (String) -> Unit,
    onRemove: (String) -> Unit,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(DsTheme.space.space4)) {
        DsSectionHeader(title = stringResource(Res.string.settings_devices))
        if (devices.isEmpty()) {
            DsText(
                text = stringResource(Res.string.settings_devices_empty),
                style = DsTheme.typography.body,
                color = DsTheme.colors.content02,
            )
        }
        devices.forEach { item ->
            val device = item.device
            DsDeviceRow(
                icon = when (device.kind) {
                    DeviceKind.Computer -> Lucide.Monitor
                    DeviceKind.Phone -> Lucide.Smartphone
                },
                name = device.name,
                detail = detail(device),
                status = seenText(item.seen),
                isOnline = item.seen == DeviceSeen.Online,
                mark = when {
                    device.isThisPhone -> stringResource(Res.string.settings_device_this_phone)

                    device.isOttoHere -> stringResource(Res.string.settings_device_otto_here)

                    device.localOtto != null -> stringResource(
                        Res.string.settings_device_local_otto,
                        localOttoText(device.localOtto),
                    )

                    else -> null
                },
                note = when {
                    device.kind != DeviceKind.Computer -> null
                    device.testPhone != null -> stringResource(Res.string.settings_device_test_phone, device.testPhone)
                    else -> stringResource(Res.string.settings_device_no_test_phone)
                },
                noteIcon = Lucide.FlaskConical.takeIf { device.kind == DeviceKind.Computer },
                onClick = { onRename(device.id) },
            )
            if (item.canRemove) {
                DsIconButton(
                    icon = Lucide.Trash2,
                    contentDescription = stringResource(Res.string.settings_remove),
                    onClick = { onRemove(device.id) },
                    emphasis = DsButtonEmphasis.quiet,
                    size = DsButtonSize.small,
                )
            }
        }
        DsSettingRow(
            icon = Lucide.Plus,
            title = stringResource(Res.string.settings_add_device),
            onClick = onAdd,
        )
    }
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
