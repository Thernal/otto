package io.thernal.otto.features.sessions.impl.presentation.view.chat.model

import androidx.compose.runtime.Immutable

/** One thing to pick at a point; [id] is what answers it, [isPick] marks Otto's. */
@Immutable
data class ChatPointChoice(
    val id: String,
    val label: String,
    val detail: String? = null,
    val isPick: Boolean = false,
)
