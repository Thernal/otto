package io.thernal.otto.desktop

import io.thernal.otto.core.daemon.DaemonFiles
import io.thernal.otto.core.daemon.UploadResult
import java.io.File
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.nio.file.StandardOpenOption
import java.time.LocalDate

/**
 * Where a file sent to Otto is kept when the daemon is too old to take it ([UploadResult.OldDaemon]): the daemon's own
 * place and names — `~/.cache/otto-work/attachments/<date>/<name>`, a name taken gets `-2`, `-3`, … — so the message
 * reads the same either way.
 */
class AttachmentStore(
    private val root: File? = null,
) {
    /** [bytes] kept as [name] in [date]'s folder, never over a file there; its real path. */
    fun store(name: String, bytes: ByteArray, date: LocalDate = LocalDate.now()): File {
        val kept = root ?: DaemonFiles.current.file("~/.cache/otto-work/attachments")
        val folder = File(kept, date.toString()).apply { mkdirs() }
        val clean = clean(name)
        val dot = clean.lastIndexOf('.').takeIf { it > 0 }
        val stem = dot?.let { clean.substring(0, it) } ?: clean
        val extension = dot?.let { clean.substring(it) }.orEmpty()
        for (n in 1..TRIES) {
            val file = File(folder, if (n == 1) clean else "$stem-$n$extension")
            try {
                Files.write(file.toPath(), bytes, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)
                return file.canonicalFile
            } catch (_: FileAlreadyExistsException) {
                continue
            }
        }
        error("$TRIES files named $clean in $folder already")
    }

    /** Its last part, with no folder, control character, colon or leading dot. */
    private fun clean(name: String): String {
        val last = name.split('/', '\\').last()
        val cleaned = last.map { if (it.isISOControl() || it == ':') '_' else it }.joinToString("").trim().trimStart('.').trim()
        return cleaned.ifEmpty { "attachment" }
    }

    private companion object {
        const val TRIES = 1000
    }
}
