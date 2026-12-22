package io.thernal.otto.features.otto.impl.data.source

import android.app.KeyguardManager
import io.thernal.otto.core.platform.api.data.PlatformContext

actual fun ottoScreenLock(platformContext: PlatformContext): OttoScreenLock {
    val keyguard = platformContext.context.getSystemService(KeyguardManager::class.java)
    return OttoScreenLock { keyguard?.isDeviceSecure == true }
}
