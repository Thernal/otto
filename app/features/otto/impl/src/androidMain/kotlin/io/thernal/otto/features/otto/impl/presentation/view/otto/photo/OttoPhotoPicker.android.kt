package io.thernal.otto.features.otto.impl.presentation.view.otto.photo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import io.thernal.otto.features.otto.impl.domain.model.OttoPhoto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max

@Composable
internal actual fun rememberOttoPhotoPicker(onPicked: (OttoPhoto) -> Unit): (() -> Unit)? {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val picked by rememberUpdatedState(onPicked)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch { withContext(Dispatchers.IO) { scaled(context = context, uri = uri) }?.let(picked) } // TODO: Detekt [InjectDispatcher: Dispatcher IO is used without dependency injection.]
        }
    }
    return { launcher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
}

/** The photo as a JPEG whose longer side is at most [OTTO_PHOTO_MAX_SIDE], under the size one database node takes; `null` if unreadable. */
private fun scaled(
    context: Context,
    uri: Uri,
): OttoPhoto? {
    val resolver = context.contentResolver
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    val longer = max(bounds.outWidth, bounds.outHeight)
    if (longer <= 0) {
        return null
    }
    var sample = 1
    while (longer / (sample * 2) >= OTTO_PHOTO_MAX_SIDE) {
        sample *= 2
    }
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    val decoded = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) } ?: return null
    val ratio = OTTO_PHOTO_MAX_SIDE.toFloat() / max(decoded.width, decoded.height)
    val bitmap = if (ratio < 1f) {
        Bitmap.createScaledBitmap(decoded, (decoded.width * ratio).toInt(), (decoded.height * ratio).toInt(), true)
    } else {
        decoded
    }
    var quality = OTTO_PHOTO_START_QUALITY
    var bytes: ByteArray
    do {
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
        bytes = out.toByteArray()
        quality -= OTTO_PHOTO_QUALITY_STEP
    } while (bytes.size > OTTO_PHOTO_MAX_BYTES && quality >= OTTO_PHOTO_MIN_QUALITY)
    if (bytes.size > OTTO_PHOTO_MAX_BYTES) {
        return null
    }
    return OttoPhoto(name = jpegName(context = context, uri = uri), mime = JPEG, bytes = bytes)
}

private fun jpegName(
    context: Context,
    uri: Uri,
): String {
    val shown = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null } // TODO: Detekt [BracesOnIfStatements: Missing braces on this branch, add them.]
    val stem = (shown ?: "photo").substringBeforeLast(delimiter = '.')
    return "$stem.jpg"
}

private const val JPEG = "image/jpeg"
