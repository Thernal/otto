package io.thernal.otto.features.sessions.impl.domain.model

/** The folders in [path] of a computer, by name; [parent] is `null` at the top, [isCut] when there are more. */
data class AgentFolders(
    val path: String,
    val parent: String?,
    val folders: List<AgentFolder>,
    val isCut: Boolean,
)

/** One of them; [isRepo] is a git checkout. */
data class AgentFolder(
    val name: String,
    val isRepo: Boolean,
)
