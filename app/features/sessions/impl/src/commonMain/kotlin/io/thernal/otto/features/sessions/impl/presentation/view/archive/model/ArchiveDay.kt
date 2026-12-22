package io.thernal.otto.features.sessions.impl.presentation.view.archive.model

import androidx.compose.runtime.Immutable
import kotlinx.collections.immutable.ImmutableList

/** The chats closed on one day, [label] naming it. */
@Immutable
data class ArchiveDay(
    val label: String,
    val rows: ImmutableList<ArchiveRowItem>,
)
