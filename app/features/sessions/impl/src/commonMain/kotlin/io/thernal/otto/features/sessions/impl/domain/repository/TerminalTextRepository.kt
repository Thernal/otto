package io.thernal.otto.features.sessions.impl.domain.repository

import kotlinx.coroutines.flow.Flow

/** The size the owner gave a terminal's text with two fingers, in `sp`, kept on the phone. */
interface TerminalTextRepository {
    /** The size kept, then every change to it; `null` before any. */
    fun size(): Flow<Float?>

    suspend fun setSize(size: Float)
}
