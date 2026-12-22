package io.thernal.otto.features.otto.impl.presentation.view.otto.photo

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import io.thernal.otto.features.otto.impl.domain.model.OttoPickedFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.nio.file.Files

@Suppress("InjectDispatcher") // The files' own dispatcher, chosen once here for the platform.
@Composable
internal actual fun rememberOttoFilePicker(onPicked: (OttoPickedFile) -> Unit): (() -> Unit)? {
    val scope = rememberCoroutineScope()
    val picked by rememberUpdatedState(onPicked)
    return {
        pickFile(title = "Attach a file")?.let { file ->
            scope.launch { picked(withContext(Dispatchers.IO) { described(file = file) }) }
        }
    }
}

/** The file chosen in the system's open panel, of a type in [extensions] when there are any; `null` when cancelled. */
internal fun pickFile(
    title: String,
    extensions: Set<String> = emptySet(),
): File? {
    val dialog = FileDialog(null as Frame?, title, FileDialog.LOAD)
    if (extensions.isNotEmpty()) {
        dialog.setFilenameFilter { _, name -> name.substringAfterLast('.', "").lowercase() in extensions }
    }
    dialog.isVisible = true
    return dialog.files.orEmpty().firstOrNull(File::isFile)
}

/** What the system says of [file]; its content is not read. */
internal fun described(file: File): OttoPickedFile {
    return OttoPickedFile(
        uri = file.toURI().toString(),
        name = file.name,
        mime = runCatching { Files.probeContentType(file.toPath()) }.getOrNull() ?: ANY_TYPE,
        size = file.length(),
    )
}

private const val ANY_TYPE = "application/octet-stream"
