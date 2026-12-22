package io.thernal.otto.features.otto.impl.presentation.view.otto.photo

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import io.thernal.otto.features.otto.impl.domain.model.OttoPickedFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal actual fun rememberOttoFilePicker(onPicked: (OttoPickedFile) -> Unit): (() -> Unit)? {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val picked by rememberUpdatedState(onPicked)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch { picked(withContext(Dispatchers.IO) { described(context = context, uri = uri) }) } // TODO: Detekt [InjectDispatcher: Dispatcher IO is used without dependency injection.]
        }
    }
    return { launcher.launch(arrayOf(ANY_TYPE)) }
}

/** The name, type and size the system reports for [uri]; the content itself is not opened. */
private fun described(
    context: Context,
    uri: Uri,
): OttoPickedFile {
    val resolver = context.contentResolver
    var name: String? = null
    var size: Long? = null
    resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) {
            name = cursor.getString(0)
            size = if (cursor.isNull(1)) null else cursor.getLong(1) // TODO: Detekt [BracesOnIfStatements: Missing braces on this branch, add them.]
        }
    }
    // A provider that gives no size column often still knows the file's length by its descriptor.
    val reported = size?.takeIf { length -> length >= 0 }
        ?: runCatching { resolver.openFileDescriptor(uri, "r")?.use { descriptor -> descriptor.statSize } }
            .getOrNull()
            ?.takeIf { length -> length >= 0 }
    return OttoPickedFile(
        uri = uri.toString(),
        name = name ?: uri.lastPathSegment ?: "file",
        mime = resolver.getType(uri) ?: ANY_TYPE_FALLBACK,
        size = reported,
    )
}

private const val ANY_TYPE = "*/*"
private const val ANY_TYPE_FALLBACK = "application/octet-stream"
