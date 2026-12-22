package io.thernal.otto.features.sessions.impl.presentation.view.group.model

import androidx.compose.runtime.Immutable

/** An answer on the action bar: a permission's allow or deny, or one of a question's choices. */
@Immutable
sealed interface GroupReply {
    data class Permit(
        val isAllowed: Boolean,
    ) : GroupReply

    data class Choose(
        val optionId: String,
        val label: String,
    ) : GroupReply
}
