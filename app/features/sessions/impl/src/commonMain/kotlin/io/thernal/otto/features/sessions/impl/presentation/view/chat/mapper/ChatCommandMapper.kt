package io.thernal.otto.features.sessions.impl.presentation.view.chat.mapper

import otto.features.sessions.impl.generated.resources.Res
import otto.features.sessions.impl.generated.resources.sessions_rejected
import otto.features.sessions.impl.generated.resources.sessions_unanswered
import io.thernal.otto.core.presentation.api.string.UiString
import io.thernal.otto.core.presentation.api.string.ui
import io.thernal.otto.features.commands.api.domain.model.CommandOutcome

/** Why a command did not run, as the screen says it; `null` once it ran. */
internal fun CommandOutcome.toChatError(): UiString? {
    return when (this) {
        is CommandOutcome.Done -> null
        is CommandOutcome.Failed -> error.ui()
        is CommandOutcome.Rejected -> Res.string.sessions_rejected.ui(error)
        CommandOutcome.Unanswered -> Res.string.sessions_unanswered.ui()
    }
}
