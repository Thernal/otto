package io.thernal.otto.features.sessions.impl.presentation.view.chat.model

import androidx.compose.runtime.Immutable
import io.thernal.otto.features.sessions.api.domain.model.AgentPoint
import io.thernal.otto.features.sessions.api.domain.model.SessionState
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/**
 * The agent as its computer reports it: [path] is its repo's, else the folder it works in; [parentName] started it
 * it started [childCount] more, which with theirs are [descendantCount]. [since]: when it got to its [state].
 * [subagents] are the [childCount] it started, the ones that wait first. [computer] is the name of the one it runs on.
 */
@Immutable
data class ChatAgent(
    val name: String,
    val state: SessionState,
    val repo: String,
    val path: String,
    val branch: String?,
    val isWorktree: Boolean,
    val model: String?,
    val account: String,
    val context: Int?,
    val parentId: String?,
    val parentName: String?,
    val childCount: Int,
    val descendantCount: Int,
    val lastLine: String?,
    val since: Long,
    val sinceTime: String,
    val point: AgentPoint?,
    val subagents: ImmutableList<ChatSubagent> = persistentListOf(),
    val computer: String? = null,
    /** What it waits on while it is pending or asks, in its own words. */
    val about: String? = null,
    /** It is pending and its turn is over. */
    val isInBackground: Boolean = false,
    /** Where its work can be moved to. */
    val otherAccounts: ImmutableList<ChatAccount> = persistentListOf(),
)
