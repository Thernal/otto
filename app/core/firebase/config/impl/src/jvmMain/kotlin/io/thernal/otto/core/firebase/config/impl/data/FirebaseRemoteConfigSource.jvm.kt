package io.thernal.otto.core.firebase.config.impl.data

import io.thernal.otto.core.firebase.config.api.domain.RemoteConfigSource
import kotlin.time.Duration

/**
 * The desktop has no Firebase SDK, so it has no Remote Config: nothing is ever activated or fetched, and every key
 * reads its default. An app that wants server values on the desktop provides its own [RemoteConfigSource].
 */
@Suppress("UnusedParameter") // The expect's parameters; a desktop fetch has nothing to throttle or bound.
actual fun firebaseRemoteConfigSource(
    minimumFetchInterval: Duration,
    fetchTimeout: Duration,
): RemoteConfigSource {
    return StaticRemoteConfigSource()
}
