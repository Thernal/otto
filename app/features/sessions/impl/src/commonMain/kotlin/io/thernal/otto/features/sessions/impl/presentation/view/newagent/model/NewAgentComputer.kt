package io.thernal.otto.features.sessions.impl.presentation.view.newagent.model

import androidx.compose.runtime.Immutable
import kotlinx.collections.immutable.ImmutableList

/** A computer an agent can open on; [accounts] are its aliases. */
@Immutable
data class NewAgentComputer(
    val id: String,
    val name: String,
    val isOnline: Boolean,
    val accounts: ImmutableList<String>,
)
