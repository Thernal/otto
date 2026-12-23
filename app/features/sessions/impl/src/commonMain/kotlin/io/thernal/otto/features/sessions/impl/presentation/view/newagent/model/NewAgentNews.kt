package io.thernal.otto.features.sessions.impl.presentation.view.newagent.model

import androidx.compose.runtime.Immutable
import io.thernal.otto.core.presentation.api.string.UiString

/** What the computer says about this start, above its options; none while all is as the keys show. */
@Immutable
sealed interface NewAgentNews {
    data object NoComputer : NewAgentNews

    data class Offline(
        val computer: String,
    ) : NewAgentNews

    data object Reading : NewAgentNews

    data class Unread(
        val reason: UiString,
    ) : NewAgentNews

    /** The repo is not on the computer: it is cloned from [remote] into [path] first. */
    data class NotCloned(
        val remote: String?,
        val path: String,
    ) : NewAgentNews

    /** The folder is made as the agent starts: a new project. */
    data class NewProject(
        val path: String,
    ) : NewAgentNews

    data class Cloning(
        val folder: String,
    ) : NewAgentNews

    /** The budget is full: this one starts all the same. */
    data class OverBudget(
        val used: Int,
        val budget: Int,
    ) : NewAgentNews
}
