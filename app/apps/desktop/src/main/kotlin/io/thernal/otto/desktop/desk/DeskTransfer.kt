package io.thernal.otto.desktop.desk

import java.awt.FileDialog
import java.awt.Frame
import java.awt.Image
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.Transferable
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import javax.imageio.ImageIO

/** The files a drop or the clipboard holds: files as they are, a picture as a PNG; none when it holds only text. */
internal fun Transferable.outgoing(now: Long = System.currentTimeMillis()): List<DeskOutgoing> {
    if (isDataFlavorSupported(DataFlavor.javaFileListFlavor)) {
        val files = runCatching { getTransferData(DataFlavor.javaFileListFlavor) as List<*> }.getOrDefault(emptyList<Any>())
        return files.filterIsInstance<File>().filter(File::isFile).map(DeskOutgoing::OnDisk)
    }
    if (isDataFlavorSupported(DataFlavor.imageFlavor)) {
        val image = runCatching { getTransferData(DataFlavor.imageFlavor) as Image }.getOrNull() ?: return emptyList()
        return listOf(DeskOutgoing.Picture(name = "pasted-$now.png", png = image.toPng()))
    }
    return emptyList()
}

/** Whether a drag carries something [outgoing] takes. */
internal fun Transferable.hasFiles(): Boolean =
    isDataFlavorSupported(DataFlavor.javaFileListFlavor) || isDataFlavorSupported(DataFlavor.imageFlavor)

/** What the system clipboard holds, as files; none when it holds text. */
internal fun clipboardOutgoing(): List<DeskOutgoing> =
    runCatching { Toolkit.getDefaultToolkit().systemClipboard.getContents(null)?.outgoing() }.getOrNull().orEmpty()

private fun Image.toPng(): ByteArray {
    val buffered = this as? BufferedImage ?: BufferedImage(getWidth(null), getHeight(null), BufferedImage.TYPE_INT_ARGB).also {
        it.createGraphics().apply { drawImage(this@toPng, 0, 0, null) }.dispose()
    }
    return ByteArrayOutputStream().also { ImageIO.write(buffered, "png", it) }.toByteArray()
}

/** The files the owner picks in the system's open panel; none when it is cancelled. */
internal fun pickFiles(isPhotos: Boolean = false): List<DeskOutgoing> {
    val dialog = FileDialog(null as Frame?, if (isPhotos) "Attach photos" else "Attach files", FileDialog.LOAD).apply {
        isMultipleMode = true
        if (isPhotos) {
            setFilenameFilter { _, name -> name.substringAfterLast('.', "").lowercase() in PHOTO_TYPES }
        }
        isVisible = true
    }
    return dialog.files.orEmpty().filter(File::isFile).map(DeskOutgoing::OnDisk)
}

/** What the photo picker offers, by extension. */
private val PHOTO_TYPES = setOf("png", "jpg", "jpeg", "heic", "webp", "gif")
