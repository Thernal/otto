package io.thernal.otto.desktop.desk

/** What clearing or closing this agent does, in the phone's words; [gitStatus] is its folder's state now. */
internal fun DeskAgentItem.confirmLines(isClose: Boolean, gitStatus: String?): List<String> {
    val named = branch.ifEmpty { null }
    if (!isClose) {
        return listOfNotNull(
            named?.let { "It starts fresh on $it: the folder, the branch and its files stay." }
                ?: "It starts fresh in the same folder; its files stay.",
            when {
                childCount == 1 -> "The agent it started keeps running."
                childCount > 1 -> "Its $childCount agents keep running."
                else -> null
            },
        )
    }
    return listOfNotNull(
        "The chat goes to the archive.",
        when {
            named == null -> "Its folder stays as it is."
            isWorktree -> "Its worktree stays until $named is merged, with its commits and uncommitted files."
            else -> "The branch $named stays, with its commits and uncommitted files."
        },
        gitStatus?.let { "Now: $it" },
    )
}
