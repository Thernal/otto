package io.thernal.otto.features.sessions.impl.presentation.view.newagent.components

import io.thernal.otto.features.sessions.api.domain.model.AgentHub
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.model.NewAgentComputer
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.model.NewAgentOption
import kotlinx.collections.immutable.ImmutableList

/** The open [option]'s rows as [values] say them, [selected] the one chosen; [branch] is typed under the branch's. */
internal data class NewAgentPickerState(
    val option: NewAgentOption,
    val values: ImmutableList<String>,
    val selected: Int?,
    val computers: ImmutableList<NewAgentComputer>,
    val repos: ImmutableList<AgentHub>,
    val branch: String,
)
