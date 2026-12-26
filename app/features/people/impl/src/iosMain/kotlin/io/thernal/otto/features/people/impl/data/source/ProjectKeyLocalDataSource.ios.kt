package io.thernal.otto.features.people.impl.data.source

import io.thernal.otto.core.platform.api.data.PlatformContext

/** iOS has no Firebase project yet. */
actual fun platformProjectKeyLocalDataSource(platformContext: PlatformContext): ProjectKeyLocalDataSource {
    return ProjectKeyLocalDataSource { null }
}
