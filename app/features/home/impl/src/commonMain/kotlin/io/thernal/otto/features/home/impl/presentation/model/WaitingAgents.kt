package io.thernal.otto.features.home.impl.presentation.model

import io.thernal.otto.features.asks.api.domain.model.Ask
import io.thernal.otto.features.sessions.api.domain.model.LiveSession

/**
 * What waits on the owner: the questions answered from the phone ([asks]), the agents that need them with nothing to
 * answer here ([needs]: a failure, a question at its terminal), what [finished] and what was put off ([later]).
 */
internal data class WaitingAgents(
    val asks: List<Ask>,
    val needs: List<LiveSession>,
    val finished: List<LiveSession>,
    val later: List<LiveSession>,
)
