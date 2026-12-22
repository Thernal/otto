package io.thernal.otto.features.otto.impl.presentation.view.otto.model

import androidx.compose.runtime.Immutable

/**
 * A manager in the managers sheet: the [computer] its Otto runs on, its [lastLine], and — while the computer is
 * offline — the time it was last seen ([offlineSince]); [waiting] is how many of its chats wait on the owner and
 * [isCurrent] marks the one the chat is with.
 */
@Immutable
data class OttoManagerItem(
    val macId: String,
    val computer: String,
    val lastLine: String?,
    val offlineSince: String?,
    val waiting: Int,
    val isCurrent: Boolean,
) {
    val isOnline: Boolean
        get() = offlineSince == null
}
