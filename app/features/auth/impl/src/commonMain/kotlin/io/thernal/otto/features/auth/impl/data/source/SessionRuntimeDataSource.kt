package io.thernal.otto.features.auth.impl.data.source

import kotlinx.coroutines.flow.Flow

/** The signed-in Firebase user. */
interface SessionRuntimeDataSource {
    /** The user's id now and on every change; `null` when signed out. */
    fun userId(): Flow<String?>
}

/** The session of the platform this is compiled for. */
expect fun platformSessionRuntimeDataSource(): SessionRuntimeDataSource
