package io.thernal.otto.core.protocol

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// The JSON in a manager command's `output` (`protocol/README.md` → The manager → Commands). A page of a closed
// agent's chat (`archiveOpen`) is shaped as `history`'s.

/** `agentStart`: the session opened, or [isCloning] while the repo is fetched first. */
@Serializable
data class AgentStartOutputDto(
    val sessionId: String? = null,
    @SerialName("cloning")
    val isCloning: Boolean = false,
)

/** `switchAlias`: the session the work goes on in. */
@Serializable
data class AgentMoveOutputDto(
    val sessionId: String,
)

/** `hubsList`. */
@Serializable
data class HubsListDto(
    val repos: List<HubRepoDto>,
)

/** A repo of the vault's project hubs; [isPresent] is `false` when it must be cloned from [remote] first. */
@Serializable
data class HubRepoDto(
    val hub: String,
    val name: String,
    val path: String,
    val remote: String? = null,
    @SerialName("present")
    val isPresent: Boolean? = null,
    val account: String? = null,
)

/** `foldersList`: the folders in [path], by name; [parent] is absent at the top. */
@Serializable
data class FoldersListDto(
    val path: String,
    val parent: String? = null,
    val folders: List<FolderDto>,
    @SerialName("cut")
    val isCut: Boolean? = null,
)

/** A folder in one listed; [isRepo] is `true` for a git checkout. */
@Serializable
data class FolderDto(
    val name: String,
    @SerialName("repo")
    val isRepo: Boolean? = null,
)

/** `archiveSearch`, newest first. */
@Serializable
data class ArchiveSearchDto(
    val results: List<ArchiveHitDto>,
)

/** An [ArchiveDto]'s fields beside its [sessionId] and the [hit] that matched. */
@Serializable
data class ArchiveHitDto(
    val sessionId: String,
    val hit: String? = null,
    val name: String? = null,
    val repo: AgentRepoDto? = null,
    val branch: String? = null,
    val model: String? = null,
    val opened: Long? = null,
    val closed: Long? = null,
    val took: Long? = null,
    val state: LiveState? = null,
    val result: String? = null,
    val checked: String? = null,
)
