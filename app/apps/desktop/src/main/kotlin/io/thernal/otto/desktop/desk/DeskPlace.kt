package io.thernal.otto.desktop.desk

/** Where a new agent works: left to its computer ([Auto]), the repo's checkout, or a worktree of its own. */
enum class DeskPlace {
    Auto,
    Checkout,
    Worktree,
}
