package io.thernal.otto.features.sessions.impl.presentation.view.group.attach.contract

import androidx.compose.runtime.Immutable

/** What is on its way into a terminal: its name, and how much of it is up; none while nothing is. */
@Immutable
data class GroupAttachState(
    val name: String? = null,
    val percent: Int = 0,
)
