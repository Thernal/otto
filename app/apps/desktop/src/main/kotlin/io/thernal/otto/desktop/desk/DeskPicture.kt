package io.thernal.otto.desktop.desk

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Image

/** The picture [read] gives, decoded off the main thread; `null` while it loads or when it is no picture. */
@Composable
internal fun rememberPicture(key: Any, read: () -> ByteArray?): State<ImageBitmap?> = produceState<ImageBitmap?>(null, key) {
    value = withContext(Dispatchers.IO) {
        runCatching { read()?.let { Image.makeFromEncoded(it).toComposeImageBitmap() } }.getOrNull()
    }
}
