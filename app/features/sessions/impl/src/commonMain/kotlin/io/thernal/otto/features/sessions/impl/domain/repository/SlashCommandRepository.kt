package io.thernal.otto.features.sessions.impl.domain.repository

import io.thernal.otto.features.sessions.impl.domain.model.SlashCommand
import kotlinx.coroutines.flow.Flow

/** What may follow `/` in a session's chat, as the session's computer lists it. */
interface SlashCommandRepository {
    /**
     * The session's slash commands: what this phone read for it last, at once, then the computer's. Throws with the
     * computer's reason when it does not answer, after what was kept.
     */
    fun slashCommands(
        macId: String,
        sessionId: String,
    ): Flow<List<SlashCommand>>
}
