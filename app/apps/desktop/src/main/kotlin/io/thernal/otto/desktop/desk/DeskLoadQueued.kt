package io.thernal.otto.desktop.desk

/** A start Otto holds back: [detail] says whose it is and what it waits for. */
data class DeskLoadQueued(
    val name: String,
    val detail: String,
)
