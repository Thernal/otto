package io.thernal.otto.features.sessions.impl.presentation.view.closed.mapper

import io.thernal.otto.features.sessions.api.domain.model.ArchivedAgent
import io.thernal.otto.features.sessions.api.presentation.navigation.NewAgentSharedRoute

/**
 * A new agent where this one worked: its computer, repo and model, and — unless that is the repo's main branch,
 * which its checkout holds — a worktree on its branch.
 */
internal fun ArchivedAgent.toReopenRoute(): NewAgentSharedRoute {
    return NewAgentSharedRoute(
        macId = macId,
        path = repo?.path,
        branch = branch?.takeUnless { it.isBlank() || it in MainBranches || repo == null },
        model = model,
    )
}

private val MainBranches = setOf("main", "master")
