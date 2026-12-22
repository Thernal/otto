package io.thernal.otto.features.asks.impl.domain.repository

import io.thernal.otto.features.asks.api.domain.model.Ask
import io.thernal.otto.features.asks.api.domain.repository.AskSharedRepository

interface AskRepository : AskSharedRepository {
    /** The ask as the database holds it now; `null` when it is gone, or is not read in time. */
    suspend fun find(askId: String): Ask?
}
