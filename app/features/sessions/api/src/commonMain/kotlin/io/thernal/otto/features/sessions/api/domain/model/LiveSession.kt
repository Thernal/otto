package io.thernal.otto.features.sessions.api.domain.model

/** An agent: a session a computer's hooks see; [context] is the share of its context window used, 0–100. The fields from
 * [name] on are `null` from a daemon older than the manager; [worktree] is `null` in the repo's checkout. */
data class LiveSession(
    val macId: String,
    val id: String,
    val accountId: String,
    val alias: String,
    val project: String,
    val cwd: String,
    val state: SessionState,
    val title: String?,
    val lastLine: String?,
    val model: String?,
    val context: Int?,
    val isInTmux: Boolean,
    val updatedAt: Long,
    val name: String? = null,
    val repo: AgentRepo? = null,
    val branch: String? = null,
    val worktree: String? = null,
    val parentId: String? = null,
    val origin: AgentOrigin? = null,
    val since: Long? = null,
    val point: AgentPoint? = null,
    val load: AgentLoad? = null,
    /** What it waits on while it is [SessionState.Pending] or asks, in its own words. */
    val about: String? = null,
    /** It is [SessionState.Pending] and its turn is over. */
    val isInBackground: Boolean = false,
    /** Its terminal is at its prompt, also while it says it waits on the owner: no menu takes what is typed. */
    val isAtPrompt: Boolean = false,
    /** When its last turn ended by itself, while it rests since: finished until the owner has looked. */
    val finishedAt: Long? = null,
) {
    /** The folder it works in: its repo's checkout, else the one it opened in, for a worktree the checkout it is of. */
    val folder: String get() = repo?.path ?: cwd.substringBefore(delimiter = WORKTREES).trimEnd('/')

    /** A question's menu or a dialog stands in its terminal: what is typed there would answer it. */
    val isAtMenu: Boolean
        get() = !isAtPrompt && state in setOf(SessionState.Asks, SessionState.Permission, SessionState.Stuck)

    /** Its project on its computer: the vault hub its repo is in, else the folder itself. */
    val projectId: String get() = repo?.hub ?: folder

    val projectName: String get() = projectId.trimEnd('/').substringAfterLast('/')

    /** Its name among every computer's agents, where the phone keeps something of it. */
    val key: String get() = "$macId|$id"

    /** Since when it waits on the owner, while it does: it finished then, or asked. */
    val waitsSince: Long get() = finishedAt ?: since ?: updatedAt
}

/** Where a repo's worktrees stand: in a folder beside it, named after it. */
private const val WORKTREES = ".worktrees/"
