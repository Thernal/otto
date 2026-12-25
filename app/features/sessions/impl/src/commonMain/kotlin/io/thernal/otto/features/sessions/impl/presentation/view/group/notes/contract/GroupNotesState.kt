package io.thernal.otto.features.sessions.impl.presentation.view.group.notes.contract

import androidx.compose.runtime.Immutable
import io.thernal.otto.core.protocol.reply.ReplyLine
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.persistentSetOf

/**
 * The comments on what the shown agent said, by the line's place in [lines]. [drafts] are kept and not sent, the one on
 * the line [writing] not among them.
 */
@Immutable
data class GroupNotesState(
    val lines: ImmutableList<ReplyLine> = persistentListOf(),
    val comments: ImmutableMap<Int, String> = persistentMapOf(),
    val drafts: ImmutableList<Int> = persistentListOf(),
    val sent: ImmutableSet<Int> = persistentSetOf(),
    val words: String = "",
    val writing: Int? = null,
    val isChoosing: Boolean = false,
    val isReading: Boolean = false,
    val isListed: Boolean = false,
    val isSending: Boolean = false,
)
