package io.thernal.otto.features.people.impl.data.source

import io.thernal.otto.core.platform.api.data.PlatformContext

/** The Firebase project's public web API key, which another person's computer signs in with; `null` with no project. */
fun interface ProjectKeyLocalDataSource {
    fun projectKey(): String?
}

expect fun platformProjectKeyLocalDataSource(platformContext: PlatformContext): ProjectKeyLocalDataSource
