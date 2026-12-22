package io.thernal.otto.features.asks.impl.presentation.notification.model

enum class NoticeChannel {
    /** What needs the owner: it may interrupt. */
    NeedsYou,

    /** An agent's note while it works or rests. */
    Agents,

    Otto,

    /** No sound: an agent done, or Otto ready in the background. */
    Quiet,
}
