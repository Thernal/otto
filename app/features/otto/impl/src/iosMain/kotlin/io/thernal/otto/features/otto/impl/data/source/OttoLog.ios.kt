package io.thernal.otto.features.otto.impl.data.source

import platform.Foundation.NSLog

actual fun ottoLog(): OttoLog {
    return OttoLog { message -> NSLog("Otto: %s", message) }
}
