package io.thernal.otto.features.otto.impl.data.source

import io.thernal.otto.core.platform.api.data.PlatformContext
import kotlinx.cinterop.ExperimentalForeignApi
import platform.LocalAuthentication.LAContext
import platform.LocalAuthentication.LAPolicyDeviceOwnerAuthentication

/** A passcode set: the policy that falls back to it can be evaluated. */
@OptIn(ExperimentalForeignApi::class)
actual fun ottoScreenLock(platformContext: PlatformContext): OttoScreenLock {
    return OttoScreenLock { LAContext().canEvaluatePolicy(LAPolicyDeviceOwnerAuthentication, error = null) }
}
