package io.thernal.otto.features.otto.impl.data.source

import io.thernal.otto.core.platform.api.data.PlatformContext

/** A JVM cannot tell whether the account has a password, so it never says it has: no action card runs on its word. */
actual fun ottoScreenLock(platformContext: PlatformContext): OttoScreenLock {
    return OttoScreenLock { false }
}
