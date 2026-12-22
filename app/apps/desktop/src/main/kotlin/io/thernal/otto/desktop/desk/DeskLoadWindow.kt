package io.thernal.otto.desktop.desk

/** [used]: 0–100; [resets]: when it is whole again (`17:00`, `Monday`), while some of it is used. */
data class DeskLoadWindow(
    val used: Int,
    val resets: String?,
)
