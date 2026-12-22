package io.thernal.otto.desktop.desk

import io.thernal.otto.core.daemon.DaemonFiles
import io.thernal.otto.core.daemon.HostOs
import io.thernal.otto.core.protocol.ChatFileDto
import java.awt.Desktop
import java.io.File

/** How the desktop opens a file it was handed: text is read in the app, the rest is the system's. */
internal enum class DeskFileKind(val label: String) {
    Markdown("Markdown"),
    Text("Text"),
    Pdf("PDF"),
    Image("Image"),
    Other("File"),
}

/** This computer's own copy of the file, or `null` when the message names none. */
internal fun ChatFileDto.localFile(files: DaemonFiles = DaemonFiles.current): File? = path?.let(files::file)

/** `true` while the copy is still in the cache; the owner may clean it any time. */
internal fun ChatFileDto.isHere(files: DaemonFiles = DaemonFiles.current): Boolean = localFile(files)?.isFile == true

internal fun ChatFileDto.kind(): DeskFileKind {
    val extension = name.substringAfterLast('.', "").lowercase()
    return when {
        mime == "text/markdown" || extension == "md" || extension == "markdown" -> DeskFileKind.Markdown
        mime.startsWith("text/") || extension in TEXT_EXTENSIONS || mime == "application/json" -> DeskFileKind.Text
        mime == "application/pdf" || extension == "pdf" -> DeskFileKind.Pdf
        mime.startsWith("image/") -> DeskFileKind.Image
        else -> DeskFileKind.Other
    }
}

/** The text the in-app viewer reads, at most [limit] bytes of it; the rest is [Text.isCut]. */
internal class DeskFileText(val text: String, val isCut: Boolean)

internal fun File.readText(limit: Int = VIEW_LIMIT): DeskFileText = inputStream().use { stream ->
    val bytes = stream.readNBytes(limit + 1)
    DeskFileText(text = String(bytes, 0, minOf(bytes.size, limit), Charsets.UTF_8), isCut = bytes.size > limit)
}

/** Opens [file] with the system's app; its content is only ever read or handed over, never run here. */
internal fun openWithSystem(file: File) {
    if (Desktop.isDesktopSupported()) runCatching { Desktop.getDesktop().open(file) }
}

/** Shows [file] in the system's file manager. */
internal fun revealInFolder(file: File) {
    runCatching { ProcessBuilder(revealCommand(file)).start() }
}

/**
 * The command that shows [file]: selected in Finder or in the Explorer; a Linux has no common way to select one, so its
 * folder opens. The path is an argument, never a shell string.
 */
internal fun revealCommand(file: File, os: HostOs = HostOs.current): List<String> = when (os) {
    HostOs.MacOs -> listOf("open", "-R", file.path)
    HostOs.Windows -> listOf("explorer.exe", "/select,", file.path)
    HostOs.Linux -> listOf("xdg-open", file.absoluteFile.parent)
}

/** The words of the key that shows a file. */
internal fun revealWords(os: HostOs = HostOs.current): String = if (os == HostOs.MacOs) "Show in Finder" else "Show in folder"

/** Where the owner is told to open a file. */
internal fun fileManagerName(os: HostOs = HostOs.current): String = if (os == HostOs.MacOs) "Finder" else "its folder"

private val TEXT_EXTENSIONS = setOf("txt", "log", "json")
private const val VIEW_LIMIT = 1_048_576
