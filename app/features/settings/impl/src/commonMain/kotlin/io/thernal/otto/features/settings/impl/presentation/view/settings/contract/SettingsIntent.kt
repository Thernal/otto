package io.thernal.otto.features.settings.impl.presentation.view.settings.contract

import io.thernal.otto.core.storage.api.data.SoundInput
import io.thernal.otto.core.storage.api.data.ThemeMode
import io.thernal.otto.features.settings.impl.domain.model.DesktopLink

sealed interface SettingsIntent {
    data class SetMode(val mode: ThemeMode) : SettingsIntent

    data class SetAccent(val hue: Int) : SettingsIntent

    /** A hue from the slider: it stays open while it is dragged. */
    data class SetHue(val hue: Int) : SettingsIntent

    data object OpenHue : SettingsIntent

    data class SetInput(val input: SoundInput) : SettingsIntent

    data class SetLanguage(val tag: String) : SettingsIntent

    data class SetVoice(val voice: String) : SettingsIntent

    data class StartRename(val deviceId: String) : SettingsIntent

    data class ChangeName(val text: String) : SettingsIntent

    data object SubmitName : SettingsIntent

    data object CancelRename : SettingsIntent

    data class AskRemove(val deviceId: String) : SettingsIntent

    data object ConfirmRemove : SettingsIntent

    data object CancelRemove : SettingsIntent

    data object AddDevice : SettingsIntent

    /** The pairing screen's camera read this text, a desktop's `otto://add?…` link. */
    data class ReadAddLink(val text: String) : SettingsIntent

    /** The owner confirmed adding the desktop [link] stands for. */
    data class AddDesktop(val link: DesktopLink) : SettingsIntent

    data object SignOut : SettingsIntent
}
