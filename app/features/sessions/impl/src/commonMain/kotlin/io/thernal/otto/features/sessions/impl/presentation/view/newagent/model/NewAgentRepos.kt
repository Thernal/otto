package io.thernal.otto.features.sessions.impl.presentation.view.newagent.model

import androidx.compose.runtime.Immutable
import io.thernal.otto.core.presentation.api.string.UiString
import io.thernal.otto.features.sessions.api.domain.model.AgentHub
import kotlinx.collections.immutable.ImmutableList

/** The repos a computer offers: asked for, read, or not read with its reason. */
@Immutable
sealed interface NewAgentRepos {
    data object Loading : NewAgentRepos

    data class Loaded(
        val repos: ImmutableList<AgentHub>,
    ) : NewAgentRepos

    data class Failed(
        val reason: UiString,
    ) : NewAgentRepos
}
