package io.thernal.otto.features.settings.impl.presentation.view.settings.contract

import io.thernal.otto.core.storage.api.data.SoundSettings
import io.thernal.otto.core.storage.api.data.ThemeSettings
import io.thernal.otto.features.settings.impl.presentation.view.settings.model.DeviceItem
import io.thernal.otto.features.settings.impl.presentation.view.settings.model.RenameDraft
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/**
 * [theme] and [sound] are what is stored, [devices] what the database says now. [isHueOpen] shows the hue slider;
 * [rename] is the name being typed, [removal] the device the owner is asked about.
 */
data class SettingsState(
    val theme: ThemeSettings = ThemeSettings(),
    val sound: SoundSettings = SoundSettings(),
    val devices: ImmutableList<DeviceItem> = persistentListOf(),
    val isHueOpen: Boolean = false,
    val rename: RenameDraft? = null,
    val removal: DeviceItem? = null,
)
