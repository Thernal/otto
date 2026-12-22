package io.thernal.otto.desktop.desk

/** What the archive's page asks of the app. */
data class DeskArchiveActions(
    val onQuery: (String) -> Unit = {},
    val onRetry: () -> Unit = {},
    val onOpen: suspend (DeskClosed) -> Unit = {},
    val onEarlier: suspend () -> Unit = {},
)
