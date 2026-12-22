package io.thernal.otto.features.sessions.impl.presentation.view.closed.contract

sealed interface ClosedChatIntent {
    data object LoadEarlier : ClosedChatIntent

    data object Reload : ClosedChatIntent
}
