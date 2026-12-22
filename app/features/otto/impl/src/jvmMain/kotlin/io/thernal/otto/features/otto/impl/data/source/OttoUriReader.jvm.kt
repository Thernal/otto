package io.thernal.otto.features.otto.impl.data.source

import io.thernal.otto.core.platform.api.data.PlatformContext
import okio.source
import java.io.File
import java.net.URI

/** The desktop's picker gives `file:` URIs. */
actual fun ottoUriReader(platformContext: PlatformContext): OttoUriReader {
    return OttoUriReader { uri -> File(URI(uri)).source() }
}
