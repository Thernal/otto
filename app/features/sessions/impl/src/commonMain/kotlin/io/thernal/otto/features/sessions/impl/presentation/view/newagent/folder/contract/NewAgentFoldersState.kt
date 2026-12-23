package io.thernal.otto.features.sessions.impl.presentation.view.newagent.folder.contract

import androidx.compose.runtime.Immutable
import io.thernal.otto.core.presentation.api.string.UiString
import io.thernal.otto.features.sessions.impl.domain.model.AgentFolders

/**
 * A look through the folders of the computer [macId], for one an agent works in or a new project is made in: [folders]
 * are the level shown, [name] the new project's. [reason] is why the last look failed.
 */
@Immutable
data class NewAgentFoldersState(
    val macId: String? = null,
    val folders: AgentFolders? = null,
    val isReading: Boolean = false,
    val reason: UiString? = null,
    val name: String = "",
) {
    val isOpen: Boolean get() = macId != null

    /** A folder can have that name, and there is one to make it in. */
    val canCreate: Boolean
        get() = folders != null && name.trim().let { named ->
            named.isNotEmpty() && !named.startsWith(
                ".",
            ) && '/' !in named
        }
}
