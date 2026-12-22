package io.thernal.otto.desktop.desk

import io.thernal.otto.core.protocol.HubRepoDto

/** The repos offered for a new agent: asked for, read, or not read with its reason. */
sealed interface DeskRepos {
    data object Loading : DeskRepos

    data class Loaded(val repos: List<HubRepoDto>) : DeskRepos

    data class Failed(val reason: String) : DeskRepos
}
