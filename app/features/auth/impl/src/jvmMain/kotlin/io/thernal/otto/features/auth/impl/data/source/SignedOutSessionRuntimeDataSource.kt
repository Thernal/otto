package io.thernal.otto.features.auth.impl.data.source

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

actual fun platformSessionRuntimeDataSource(): SessionRuntimeDataSource {
    return SignedOutSessionRuntimeDataSource
}

/**
 * The desktop has no Firebase SDK: it reads its own computer through the daemon, and its sign-in for another
 * computer (the remote mode) is still the desktop app's own. So no session survives here.
 */
internal object SignedOutSessionRuntimeDataSource : SessionRuntimeDataSource {
    override fun userId(): Flow<String?> {
        return flowOf(null)
    }
}
