package io.thernal.otto.core.permissions.impl.presentation

import io.thernal.otto.core.permissions.api.domain.AppPermission
import io.thernal.otto.core.permissions.api.domain.PermissionStatus
import io.thernal.otto.core.permissions.impl.domain.PermissionPlatform

/**
 * The desktop asks for no runtime permissions: an app may use what it reaches, and where the system guards a device
 * (macOS's microphone and camera) the system itself asks the first time the app uses it. So every permission reads
 * [PermissionStatus.Granted], a request has nothing to show, and there are no app settings to open.
 */
internal object DesktopPermissionPlatform : PermissionPlatform {
    override fun peek(permission: AppPermission): PermissionStatus {
        return PermissionStatus.Granted
    }

    override suspend fun status(permission: AppPermission): PermissionStatus {
        return PermissionStatus.Granted
    }

    override suspend fun request(permissions: List<AppPermission>) {
        // Nothing to ask: every permission is granted.
    }

    override fun openSettings(permissions: List<AppPermission>) {
        // No app settings to open on the desktop.
    }
}
