package io.thernal.otto.features.otto.impl.data.source

import io.thernal.otto.core.platform.api.data.PlatformContext
import okio.Source

/** Opens what the picker chose — a platform URI — as a stream, so a file is read in pieces and never held whole. */
fun interface OttoUriReader {
    /** A new stream from the start of the content at [uri]; the caller closes it. Throws when it cannot be opened. */
    fun open(uri: String): Source
}

expect fun ottoUriReader(platformContext: PlatformContext): OttoUriReader
