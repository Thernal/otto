package io.thernal.otto.features.asks.impl.presentation.notification.model

/** What a push shows: the [channel] it sounds on, where a tap lands ([link]; the app without one) and its keys. */
data class PushNotice(
    val channel: NoticeChannel,
    val link: String?,
    val actions: NoticeActions,
)
