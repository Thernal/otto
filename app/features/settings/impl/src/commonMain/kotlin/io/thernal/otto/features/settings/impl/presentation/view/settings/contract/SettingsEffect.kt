package io.thernal.otto.features.settings.impl.presentation.view.settings.contract

import io.thernal.otto.core.presentation.api.string.UiString
import io.thernal.otto.features.settings.impl.domain.model.DesktopLink

sealed interface SettingsEffect {
    data class Message(
        val text: UiString,
        val isError: Boolean,
    ) : SettingsEffect

    /** The owner wants to pair another computer: the pairing screen, which scans its QR. */
    data object OpenPairing : SettingsEffect

    /** Another person's invitation was scanned: the page that takes it. */
    data class OpenJoin(val link: String) : SettingsEffect

    /** A desktop asks to be added: the view asks the owner with biometrics, then sends `AddDesktop`. */
    data class ConfirmAddDesktop(val link: DesktopLink) : SettingsEffect
}
