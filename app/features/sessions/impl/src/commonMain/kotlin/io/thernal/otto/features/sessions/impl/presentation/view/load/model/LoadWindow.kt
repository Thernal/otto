package io.thernal.otto.features.sessions.impl.presentation.view.load.model

/** [used]: 0–100; [resets]: when it is whole again (`17:00`, `Monday`), while some of it is used. */
data class LoadWindow(
    val used: Int,
    val resets: String?,
)
