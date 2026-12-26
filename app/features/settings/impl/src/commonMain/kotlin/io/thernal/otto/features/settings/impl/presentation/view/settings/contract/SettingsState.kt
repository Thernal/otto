package io.thernal.otto.features.settings.impl.presentation.view.settings.contract

import io.thernal.otto.core.storage.api.data.ThemeSettings
import io.thernal.otto.features.settings.impl.presentation.view.settings.model.DeviceItem
import io.thernal.otto.features.settings.impl.presentation.view.settings.model.PersonItem
import io.thernal.otto.features.settings.impl.presentation.view.settings.model.RenameDraft
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/**
 * [theme] is what is stored, [devices] and [people] what the database says now. [rename] is the name being typed, [removal] the
 * device the owner is asked about; [isLeaving] while they are asked whether to sign out.
 */
data class SettingsState(
    val theme: ThemeSettings = ThemeSettings(),
    val devices: ImmutableList<DeviceItem> = persistentListOf(),
    val people: ImmutableList<PersonItem> = persistentListOf(),
    val rename: RenameDraft? = null,
    val removal: DeviceItem? = null,
    val isLeaving: Boolean = false,
)
