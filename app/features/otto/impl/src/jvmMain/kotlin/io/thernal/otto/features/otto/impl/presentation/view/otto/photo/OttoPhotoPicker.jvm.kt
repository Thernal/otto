package io.thernal.otto.features.otto.impl.presentation.view.otto.photo

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import io.thernal.otto.features.otto.impl.domain.model.OttoPhoto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.Color
import java.awt.Image
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import javax.imageio.IIOImage
import javax.imageio.ImageIO
import javax.imageio.ImageWriteParam
import kotlin.math.max
import kotlin.math.roundToInt

@Suppress("InjectDispatcher") // The files' own dispatcher, chosen once here for the platform.
@Composable
internal actual fun rememberOttoPhotoPicker(onPicked: (OttoPhoto) -> Unit): (() -> Unit)? {
    val scope = rememberCoroutineScope()
    val picked by rememberUpdatedState(onPicked)
    return {
        pickFile(title = "Attach a photo", extensions = PhotoExtensions)?.let { file ->
            scope.launch { withContext(Dispatchers.IO) { photoOf(file = file) }?.let(picked) }
        }
    }
}

/**
 * The photo in [file] as a JPEG whose longer side is at most [OTTO_PHOTO_MAX_SIDE], under the size one database node
 * takes; `null` if unreadable.
 */
internal fun photoOf(file: File): OttoPhoto? {
    val decoded = try {
        ImageIO.read(file)
    } catch (
        @Suppress("SwallowedException") unreadable: IOException,
    ) {
        null
    } ?: return null
    val image = decoded.fitted()
    val bytes = generateSequence(OTTO_PHOTO_START_QUALITY) { quality -> quality - OTTO_PHOTO_QUALITY_STEP }
        .takeWhile { quality -> quality >= OTTO_PHOTO_MIN_QUALITY }
        .map { quality -> image.jpeg(quality = quality) }
        .firstOrNull { bytes -> bytes.size <= OTTO_PHOTO_MAX_BYTES }
        ?: return null
    return OttoPhoto(name = "${file.nameWithoutExtension}.jpg", mime = JPEG, bytes = bytes)
}

/** The picture no larger than a message takes, on white: a JPEG has no transparency. */
private fun BufferedImage.fitted(): BufferedImage {
    val ratio = minOf(1f, OTTO_PHOTO_MAX_SIDE.toFloat() / max(width, height))
    val fittedWidth = (width * ratio).roundToInt().coerceAtLeast(1)
    val fittedHeight = (height * ratio).roundToInt().coerceAtLeast(1)
    val source = if (ratio < 1f) {
        getScaledInstance(fittedWidth, fittedHeight, Image.SCALE_SMOOTH)
    } else {
        this
    }
    val fitted = BufferedImage(fittedWidth, fittedHeight, BufferedImage.TYPE_INT_RGB)
    val graphics = fitted.createGraphics()
    graphics.drawImage(source, 0, 0, Color.WHITE, null)
    graphics.dispose()
    return fitted
}

private fun BufferedImage.jpeg(quality: Int): ByteArray {
    val out = ByteArrayOutputStream()
    val writer = ImageIO.getImageWritersByFormatName(FORMAT).next()
    val param = writer.defaultWriteParam.apply {
        compressionMode = ImageWriteParam.MODE_EXPLICIT
        compressionQuality = quality / PERCENT
    }
    ImageIO.createImageOutputStream(out).use { stream ->
        writer.output = stream
        writer.write(null, IIOImage(this, null, null), param)
    }
    writer.dispose()
    return out.toByteArray()
}

/** What the JVM decodes by itself: no HEIC and no WebP. */
private val PhotoExtensions = setOf("png", "jpg", "jpeg", "gif", "bmp")

private const val JPEG = "image/jpeg"
private const val FORMAT = "jpeg"
private const val PERCENT = 100f
