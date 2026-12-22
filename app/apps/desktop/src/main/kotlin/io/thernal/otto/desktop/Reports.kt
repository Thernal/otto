package io.thernal.otto.desktop

import io.thernal.otto.core.daemon.DaemonFiles
import java.io.File

/** One of Otto's reports to this Mac, kept by the daemon in `~/.config/otto/inbox/<stamp>.md`. */
data class Report(val name: String, val text: String, val at: Long)

/** Otto's reports to a Mac it does not run on: what `otto inbox` shows. */
class Reports(private val folder: File? = null) {
    /** The reports, oldest first. */
    fun all(): List<Report> = (folder ?: DaemonFiles.current.file("~/.config/otto/inbox")).listFiles { file -> file.extension == "md" }
        .orEmpty()
        .sortedBy(File::getName)
        .map { file -> Report(name = file.nameWithoutExtension, text = file.readText().trim(), at = file.lastModified()) }
}
