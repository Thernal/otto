package io.thernal.otto.features.sessions.impl.presentation.view.chat.model

import androidx.compose.runtime.Immutable
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/**
 * Where the agent waits, or what it finished: said at the thread's end, its [choices] over the composer. [key] is new
 * with each point. [title] and [text] are its own words, `null` where the screen has its own; [isCode]: [text] is a
 * command or a screen's lines. [isLanded]: a link brought the owner here. A question of several is the [step]th of
 * [count]; [isMultiSelect]: its choices are picked together. [escapeKeys]: what Esc types into a stuck screen.
 */
@Immutable
data class ChatPoint(
    val key: String,
    val kind: ChatPointKind,
    val title: String? = null,
    val text: String? = null,
    val isCode: Boolean = false,
    val choices: ImmutableList<ChatPointChoice> = persistentListOf(),
    val isMultiSelect: Boolean = false,
    val step: Int = 0,
    val count: Int = 0,
    val isLanded: Boolean = false,
    val escapeKeys: String? = null,
    val time: String? = null,
)
