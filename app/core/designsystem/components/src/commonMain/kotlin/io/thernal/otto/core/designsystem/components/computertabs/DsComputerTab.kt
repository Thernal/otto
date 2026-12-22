package io.thernal.otto.core.designsystem.components.computertabs

import androidx.compose.runtime.Immutable

/** One computer's tab: its [name], how many of its agents [waiting] need the owner, and what a screen reader says. */
@Immutable
data class DsComputerTab(
    val name: String,
    val waiting: Int,
    val isOffline: Boolean,
    val description: String,
)
