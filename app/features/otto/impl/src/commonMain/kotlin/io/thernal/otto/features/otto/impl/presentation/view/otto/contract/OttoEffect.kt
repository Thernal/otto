package io.thernal.otto.features.otto.impl.presentation.view.otto.contract

import io.thernal.otto.core.presentation.api.string.UiString
import io.thernal.otto.features.otto.impl.presentation.view.otto.file.model.OttoFileItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoSayKeyItem

sealed interface OttoEffect {
    /** A line under the screen: what went wrong, or — not [isError] — that what was asked for is on its way. */
    data class Message(
        val text: UiString,
        val isError: Boolean = true,
    ) : OttoEffect

    /** [key] starts an agent: the owner confirms it is them before it goes. */
    data class CheckSayKey(
        val messageId: String,
        val key: OttoSayKeyItem,
    ) : OttoEffect

    /** The file [file] is on the phone at [path]: shown in the app or handed to another one. */
    data class OpenFile(
        val file: OttoFileItem,
        val path: String,
    ) : OttoEffect
}
