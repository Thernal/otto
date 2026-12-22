package io.thernal.otto.features.sessions.impl.presentation.view.chat.mapper

import otto.features.sessions.impl.generated.resources.Res
import otto.features.sessions.impl.generated.resources.chat_phase_asks
import otto.features.sessions.impl.generated.resources.chat_phase_done
import otto.features.sessions.impl.generated.resources.chat_phase_failed
import otto.features.sessions.impl.generated.resources.chat_phase_idle
import otto.features.sessions.impl.generated.resources.chat_phase_pending
import otto.features.sessions.impl.generated.resources.chat_phase_permission
import otto.features.sessions.impl.generated.resources.chat_phase_stuck
import otto.features.sessions.impl.generated.resources.chat_phase_working
import otto.features.sessions.impl.generated.resources.chat_subagent_tag_failed
import otto.features.sessions.impl.generated.resources.chat_subagent_tag_permission
import otto.features.sessions.impl.generated.resources.chat_subagent_tag_question
import otto.features.sessions.impl.generated.resources.chat_subagent_tag_stuck
import io.thernal.otto.features.sessions.api.domain.model.SessionState
import org.jetbrains.compose.resources.StringResource

/** The state's word, as the head of an agent's chat says it. */
internal fun SessionState.toWord(): StringResource {
    return when (this) {
        SessionState.Working -> Res.string.chat_phase_working
        SessionState.Pending -> Res.string.chat_phase_pending
        SessionState.Asks -> Res.string.chat_phase_asks
        SessionState.Permission -> Res.string.chat_phase_permission
        SessionState.Stuck -> Res.string.chat_phase_stuck
        SessionState.Idle -> Res.string.chat_phase_idle
        SessionState.Done -> Res.string.chat_phase_done
        SessionState.Failed -> Res.string.chat_phase_failed
    }
}

/** The one word a subagent that waits carries in the sheet; `null` for one that does not. */
internal fun SessionState.toTag(): StringResource? {
    return when (this) {
        SessionState.Asks -> Res.string.chat_subagent_tag_question
        SessionState.Permission -> Res.string.chat_subagent_tag_permission
        SessionState.Stuck -> Res.string.chat_subagent_tag_stuck
        SessionState.Failed -> Res.string.chat_subagent_tag_failed
        SessionState.Working, SessionState.Pending, SessionState.Idle, SessionState.Done -> null
    }
}
