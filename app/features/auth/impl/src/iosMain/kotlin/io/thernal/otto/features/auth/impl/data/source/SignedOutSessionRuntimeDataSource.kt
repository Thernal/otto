package io.thernal.otto.features.auth.impl.data.source

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

actual fun platformSessionRuntimeDataSource(): SessionRuntimeDataSource {
    return SignedOutSessionRuntimeDataSource
}

/** The iOS app has no Firebase SDK yet, so no session survives a sign-in. */
internal object SignedOutSessionRuntimeDataSource : SessionRuntimeDataSource {
    override fun userId(): Flow<String?> {
        return flowOf(null)
    }
}
