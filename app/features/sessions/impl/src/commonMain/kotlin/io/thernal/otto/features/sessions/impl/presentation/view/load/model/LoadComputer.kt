package io.thernal.otto.features.sessions.impl.presentation.view.load.model

import androidx.compose.runtime.Immutable

/** A computer the load can be shown for: one online that reports its own budget. */
@Immutable
data class LoadComputer(
    val macId: String,
    val name: String,
)
