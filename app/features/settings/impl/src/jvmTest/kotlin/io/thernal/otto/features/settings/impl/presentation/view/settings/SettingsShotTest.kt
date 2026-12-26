package io.thernal.otto.features.settings.impl.presentation.view.settings

import androidx.compose.runtime.rememberUpdatedState
import io.thernal.otto.core.designsystem.testing.PhoneShots
import io.thernal.otto.features.settings.impl.domain.model.Device
import io.thernal.otto.features.settings.impl.domain.model.DeviceKind
import io.thernal.otto.features.settings.impl.domain.model.DevicePlatform
import io.thernal.otto.features.settings.impl.presentation.view.settings.contract.SettingsState
import io.thernal.otto.features.settings.impl.presentation.view.settings.model.DeviceItem
import io.thernal.otto.features.settings.impl.presentation.view.settings.model.DeviceSeen
import io.thernal.otto.features.settings.impl.presentation.view.settings.model.PersonItem
import kotlin.test.Test
import kotlinx.collections.immutable.persistentListOf

/** Settings as a phone draws it, for a look beside the design; see [PhoneShots]. */
class SettingsShotTest {
    @Test
    fun `the settings`() {
        PhoneShots().shoot("settings") {
            SettingsContent(
                state = rememberUpdatedState(SettingsState(devices = Devices, people = People)),
                onIntent = {},
                onPerson = {},
                onAddPerson = {},
            )
        }
    }
}

private val People = persistentListOf(PersonItem(id = "person-1", name = "Mira", isIn = true, always = 2))

private val Heron = Device(
    id = "m1",
    kind = DeviceKind.Computer,
    name = "Quiet Heron",
    platform = DevicePlatform.Macos,
    detail = "27.2",
    lastSeenAtMillis = 0,
    isOttoHere = true,
)

private val Devices = persistentListOf(
    DeviceItem(device = Heron, seen = DeviceSeen.Online, canRemove = false),
    DeviceItem(
        device = Heron.copy(
            id = "m2",
            name = "Loft",
            platform = DevicePlatform.Linux,
            detail = null,
            isOttoHere = false,
        ),
        seen = DeviceSeen.Days(count = 3),
        canRemove = true,
    ),
    DeviceItem(
        device = Heron.copy(
            id = "p1",
            kind = DeviceKind.Phone,
            name = "Pixel",
            platform = DevicePlatform.Android,
            detail = null,
            isOttoHere = false,
            isThisPhone = true,
        ),
        seen = DeviceSeen.Online,
        canRemove = false,
    ),
)
