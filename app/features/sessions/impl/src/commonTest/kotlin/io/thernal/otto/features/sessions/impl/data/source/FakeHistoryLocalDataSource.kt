package io.thernal.otto.features.sessions.impl.data.source

import io.thernal.otto.features.sessions.impl.data.model.HistoryDto

/** Kept histories in memory, by `macId|sessionId`. */
class FakeHistoryLocalDataSource : HistoryLocalDataSource {
    val kept = mutableMapOf<String, HistoryDto>()

    override suspend fun read(
        macId: String,
        sessionId: String,
    ): HistoryDto? = kept["$macId|$sessionId"]

    override suspend fun write(
        macId: String,
        sessionId: String,
        history: HistoryDto,
    ) {
        kept["$macId|$sessionId"] = history
    }
}
