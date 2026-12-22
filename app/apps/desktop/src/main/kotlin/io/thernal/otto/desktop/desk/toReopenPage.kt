package io.thernal.otto.desktop.desk

/**
 * A new agent where this one worked: its computer, repo and model, and — unless that is the repo's main branch, which
 * its checkout holds — a worktree on its branch.
 */
internal fun DeskClosed.toReopenPage(): DeskPage.NewAgent = DeskPage.NewAgent(
    macId = macId,
    path = path,
    branch = branch?.takeUnless { it.isBlank() || it in MAIN_BRANCHES || path == null },
    model = model,
)

private val MAIN_BRANCHES = setOf("main", "master")
