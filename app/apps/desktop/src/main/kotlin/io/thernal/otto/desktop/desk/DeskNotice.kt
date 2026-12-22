package io.thernal.otto.desktop.desk

/** The short line above the composer that says how the last press ended; an error stays until dismissed. */
data class DeskNotice(
    val text: String,
    val isError: Boolean,
    val retry: DeskRetry = DeskRetry.None,
)
