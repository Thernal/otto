package io.thernal.otto.core.permissions.impl.presentation

import io.thernal.otto.core.permissions.api.presentation.PermissionStateProvider

actual fun platformPermissionStateProvider(): PermissionStateProvider {
    return AndroidPermissionStateProvider
}
