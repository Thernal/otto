package io.thernal.otto.core.permissions.impl.presentation

import io.thernal.otto.core.permissions.api.presentation.PermissionStateProvider

/** The provider for the platform this is compiled for; `wiring` installs it. */
expect fun platformPermissionStateProvider(): PermissionStateProvider
