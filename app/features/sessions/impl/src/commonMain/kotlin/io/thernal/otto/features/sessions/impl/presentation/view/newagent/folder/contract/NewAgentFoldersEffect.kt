package io.thernal.otto.features.sessions.impl.presentation.view.newagent.folder.contract

sealed interface NewAgentFoldersEffect {
    /** The agent works at [path], a folder still to be made when it [isNew]. */
    data class Chosen(
        val path: String,
        val isNew: Boolean,
    ) : NewAgentFoldersEffect
}
