package io.thernal.otto.features.otto.impl.presentation.view.otto.file

import androidx.compose.runtime.Composable
import java.awt.Desktop
import java.io.File
import java.io.IOException

@Composable
internal actual fun rememberOttoFileOpener(): OttoFileOpener {
    return DesktopOttoFileOpener
}

/**
 * The system picks a file's app by its extension, and for some — a script, an application, an installer — opening is
 * running. So only a file that is looked at ([isViewable]) is opened; any other is shown in its folder, for the owner
 * to decide. The JVM has no share sheet: sharing shows the file in its folder too.
 */
private object DesktopOttoFileOpener : OttoFileOpener {
    override fun open(
        path: String,
        name: String,
        mime: String,
    ): Boolean {
        val file = File(path)
        return if (isViewable(fileName = file.name)) {
            run(action = Desktop.Action.OPEN, file = file) { desktop -> desktop.open(file) }
        } else {
            reveal(file = file)
        }
    }

    override fun share(
        path: String,
        name: String,
        mime: String,
    ): Boolean {
        return reveal(file = File(path))
    }

    /** Selected in the file manager where the system can select, else its folder opened. */
    private fun reveal(file: File): Boolean {
        return run(
            action = Desktop.Action.BROWSE_FILE_DIR,
            file = file,
        ) { desktop -> desktop.browseFileDirectory(file) } ||
            run(action = Desktop.Action.OPEN, file = file) { desktop -> desktop.open(file.absoluteFile.parentFile) }
    }

    private fun run(
        action: Desktop.Action,
        file: File,
        block: (Desktop) -> Unit,
    ): Boolean {
        if (!file.isFile || !Desktop.isDesktopSupported() || !Desktop.getDesktop().isSupported(action)) {
            return false
        }
        return try {
            block(Desktop.getDesktop())
            true
        } catch (
            @Suppress("SwallowedException") none: IOException,
        ) {
            false
        }
    }
}

/** Whether [fileName] ends as a file that its app only shows: never a program, a script, an archive or a web page. */
internal fun isViewable(fileName: String): Boolean {
    return fileName.substringAfterLast(delimiter = '.', missingDelimiterValue = "").lowercase() in ViewableExtensions
}

private val ViewableExtensions = setOf(
    "png", "jpg", "jpeg", "gif", "webp", "heic", "bmp", "tiff",
    "pdf", "txt", "md", "log", "csv", "json",
    "docx", "xlsx", "pptx", "pages", "numbers", "key",
    "mp3", "m4a", "wav", "ogg", "mp4", "mov", "webm",
)
