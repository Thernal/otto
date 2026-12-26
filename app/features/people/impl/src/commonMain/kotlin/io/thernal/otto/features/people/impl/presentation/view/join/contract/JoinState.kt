package io.thernal.otto.features.people.impl.presentation.view.join.contract

import androidx.compose.runtime.Immutable
import io.thernal.otto.features.people.impl.domain.model.Joining
import io.thernal.otto.features.sessions.api.domain.model.Mac
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/**
 * Another person's invitation, taken by one of the owner's [computers] as [name]. [joining] is what came of it: whose
 * computer it is and the number both compare.
 */
@Immutable
data class JoinState(
    val computers: ImmutableList<Mac> = persistentListOf(),
    val macId: String? = null,
    val name: String = "",
    val isJoining: Boolean = false,
    val joining: Joining? = null,
)
