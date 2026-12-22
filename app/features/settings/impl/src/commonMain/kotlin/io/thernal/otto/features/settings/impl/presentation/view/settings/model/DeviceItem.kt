package io.thernal.otto.features.settings.impl.presentation.view.settings.model

import androidx.compose.runtime.Immutable
import io.thernal.otto.features.settings.impl.domain.model.Device

/** A [device] as a row: when it was [seen], and whether it can be [canRemove]d — never this phone, never a computer that is online. */
@Immutable
data class DeviceItem(
    val device: Device,
    val seen: DeviceSeen,
    val canRemove: Boolean,
)
