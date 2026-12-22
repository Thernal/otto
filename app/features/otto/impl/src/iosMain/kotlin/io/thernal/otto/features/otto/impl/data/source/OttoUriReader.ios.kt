package io.thernal.otto.features.otto.impl.data.source

import io.thernal.otto.core.platform.api.data.PlatformContext

/** Files are sent from Android only: the iOS picker offers none, so nothing is ever opened here. */
actual fun ottoUriReader(platformContext: PlatformContext): OttoUriReader {
    return OttoUriReader { uri -> error("A file cannot be read on iOS: $uri") }
}
