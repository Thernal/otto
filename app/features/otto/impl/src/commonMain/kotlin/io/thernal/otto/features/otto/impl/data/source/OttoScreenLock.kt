package io.thernal.otto.features.otto.impl.data.source

import io.thernal.otto.core.platform.api.data.PlatformContext

/**
 * Whether the phone has a secure lock screen — a PIN, a pattern, a password, biometrics behind one. The keys a
 * phone keeps in its keystore need one, so an action card runs only on such a phone; nothing is asked per Run.
 */
fun interface OttoScreenLock {
    fun isSet(): Boolean
}

expect fun ottoScreenLock(platformContext: PlatformContext): OttoScreenLock
