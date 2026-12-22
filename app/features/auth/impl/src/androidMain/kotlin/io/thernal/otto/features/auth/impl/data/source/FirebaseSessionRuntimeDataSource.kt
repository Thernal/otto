package io.thernal.otto.features.auth.impl.data.source

import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

actual fun platformSessionRuntimeDataSource(): SessionRuntimeDataSource {
    return FirebaseSessionRuntimeDataSource
}

/**
 * FirebaseAuth keeps the user across launches; its listener reports the stored one first. A build with no
 * google-services.json has no user.
 */
internal object FirebaseSessionRuntimeDataSource : SessionRuntimeDataSource {
    override fun userId(): Flow<String?> {
        return callbackFlow {
            val auth = try {
                FirebaseAuth.getInstance()
            } catch (_: IllegalStateException) {
                null
            }
            if (auth == null) {
                send(null)
                awaitClose()
                return@callbackFlow
            }
            val listener = FirebaseAuth.AuthStateListener { changed -> trySend(changed.currentUser?.uid) }
            auth.addAuthStateListener(listener)
            awaitClose { auth.removeAuthStateListener(listener) }
        }.distinctUntilChanged()
    }
}
