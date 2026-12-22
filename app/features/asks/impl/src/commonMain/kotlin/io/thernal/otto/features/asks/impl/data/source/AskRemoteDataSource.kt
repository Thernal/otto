package io.thernal.otto.features.asks.impl.data.source

import io.thernal.otto.core.protocol.AskDto
import kotlinx.coroutines.flow.Flow

interface AskRemoteDataSource {
    /** Every ask by its id, now and on every change; ends with `DatabaseException` when the rules refuse the read. */
    fun asks(): Flow<Map<String, AskDto>>

    /** The ask, now and on every change; `null` once the Mac deleted it. */
    fun ask(askId: String): Flow<AskDto?>
}
