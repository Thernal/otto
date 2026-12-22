package io.thernal.otto.core.permissions.impl.presentation

import androidx.compose.runtime.Composable
import io.thernal.otto.core.permissions.api.domain.AppPermission
import io.thernal.otto.core.permissions.api.presentation.MultiPermissionState
import io.thernal.otto.core.permissions.api.presentation.PermissionStateProvider

internal object DesktopPermissionStateProvider : PermissionStateProvider {
    @Composable
    override fun rememberPermissionState(permissions: List<AppPermission>): MultiPermissionState {
        return rememberPermissionStates(platform = DesktopPermissionPlatform, permissions = permissions)
    }
}
