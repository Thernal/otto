package io.thernal.otto.features.people.impl.data.source

import io.thernal.otto.core.platform.api.data.PlatformContext
import org.jetbrains.compose.resources.getString

/** `google-services.json`'s key, which its Gradle plugin turns into a string of the app; a build without one has none. */
actual fun platformProjectKeyLocalDataSource(platformContext: PlatformContext): ProjectKeyLocalDataSource {
    val context = platformContext.context
    return ProjectKeyLocalDataSource {
        @Suppress("DiscouragedApi") // The plugin's resource is the app's, and is not there in every build.
        val id = context.resources.getIdentifier("google_api_key", "string", context.packageName)
        if (id == 0) {
            null
        } else {
            context.getString(id)
        }
    }
}
