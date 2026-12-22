package io.thernal.otto.desktop.desk

/** What [option] is set to, as its key and the "/" menu show it. */
internal fun DeskNewAgent.valueOf(option: DeskNewOption): String = when (option) {
    DeskNewOption.Computer -> computer?.name ?: "Computer"
    DeskNewOption.Repo -> folderName ?: "Repo"
    DeskNewOption.Model -> model.name
    DeskNewOption.Permission -> permissionMode.label
    DeskNewOption.Branch -> branch.ifBlank { if (isInWorktree) "Own worktree" else "Checkout" }
    DeskNewOption.Account -> account ?: repo?.account ?: "Default account"
}
