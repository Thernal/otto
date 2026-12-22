package io.thernal.otto.features.sessions.impl.presentation.view.chat.model

/** Where a message sent from the phone is: on its way, in the session, or not sent. */
enum class ChatDelivery {
    Sending,
    Sent,
    Failed,
}
