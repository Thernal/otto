package io.thernal.otto.features.people.impl.presentation.view.invite.contract

import androidx.compose.runtime.Immutable
import io.thernal.otto.features.people.impl.domain.model.Invite
import io.thernal.otto.features.sessions.api.domain.model.Mac
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/** The [invite] of one of the [computers]; with several online the owner says which. [hasFailed]: none was made. */
@Immutable
data class InviteState(
    val isLoaded: Boolean = false,
    val computers: ImmutableList<Mac> = persistentListOf(),
    val invite: Invite? = null,
    val isInviting: Boolean = false,
    val hasFailed: Boolean = false,
)
