package io.thernal.otto.features.people.impl.data.source

import io.thernal.otto.core.platform.api.data.PlatformContext

/** The JVM target draws the screens in tests alone. */
actual fun platformProjectKeyLocalDataSource(platformContext: PlatformContext): ProjectKeyLocalDataSource {
    return ProjectKeyLocalDataSource { null }
}
