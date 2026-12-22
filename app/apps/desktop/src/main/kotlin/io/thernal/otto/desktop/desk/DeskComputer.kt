package io.thernal.otto.desktop.desk

import io.thernal.otto.core.designsystem.components.loadmeter.DsLoadSegment

/**
 * A computer an agent can open on. [accounts] are its aliases, [workingIn] the repo paths that have an agent on it,
 * [latestRepo] the one its latest agent works in.
 */
data class DeskComputer(
    val id: String,
    val name: String,
    val isOnline: Boolean,
    val isThis: Boolean = false,
    val accounts: List<String> = emptyList(),
    val workingIn: Set<String> = emptySet(),
    val latestRepo: String? = null,
    val used: Int? = null,
    val budget: Int? = null,
    /** The points its holders take, for the ring. */
    /** The clock time it was last heard, while it is not reachable. */
    val offlineSince: String? = null,
    val segments: List<DsLoadSegment> = emptyList(),
)
