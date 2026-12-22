package io.thernal.otto.features.otto.impl.data.source

import android.net.Uri
import io.thernal.otto.core.platform.api.data.PlatformContext
import okio.source
import java.io.FileNotFoundException

actual fun ottoUriReader(platformContext: PlatformContext): OttoUriReader {
    val resolver = platformContext.context.contentResolver
    return OttoUriReader { uri ->
        val stream = resolver.openInputStream(Uri.parse(uri)) ?: throw FileNotFoundException(uri)
        stream.source()
    }
}
