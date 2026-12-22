package io.thernal.otto.desktop.desk

/** What a new agent's chat asks of the app. */
data class DeskNewAgentActions(
    val onDraft: (String) -> Unit = {},
    /** A branch of one's own name, which means a worktree. */
    val onBranch: (String) -> Unit = {},
    /** Raises [DeskNewOption]'s choices, or puts them away when they are up. */
    val onOpen: (DeskNewOption) -> Unit = {},
    /** The choice at this place of the raised option. */
    val onChoose: (Int) -> Unit = {},
    val onDismissPicker: () -> Unit = {},
    val onRetry: suspend () -> Unit = {},
    val onStart: suspend () -> Unit = {},
    val onDismissNotice: () -> Unit = {},
)
