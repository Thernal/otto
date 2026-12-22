package io.thernal.otto.desktop.desk

/** What the main area shows, beside the column. The window opens on Otto's chat. */
sealed interface DeskPage {
    /** Otto's chat. */
    data object Chat : DeskPage

    /** One agent, picked in the column. */
    data class Agent(val ref: DeskAgentRef) : DeskPage

    /**
     * A new agent's chat; [macId] and [path] when it was opened from a folder. A closed agent reopened names the
     * [branch] it worked on, to go on there in a worktree, and its [model].
     */
    data class NewAgent(
        val macId: String? = null,
        val path: String? = null,
        val branch: String? = null,
        val model: String? = null,
    ) : DeskPage

    data object Archive : DeskPage

    data object Load : DeskPage

    data object Settings : DeskPage
}
