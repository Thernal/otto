package io.thernal.otto.features.otto.impl.presentation.view.otto.file.mapper

import io.thernal.otto.features.otto.impl.domain.model.OttoFile
import io.thernal.otto.features.otto.impl.presentation.view.otto.file.model.OttoFileItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.file.model.OttoFileKind

internal fun OttoFile.toOttoFileItem(): OttoFileItem {
    return OttoFileItem(
        fileId = fileId,
        name = name,
        mime = mime,
        size = size.toOttoFileSize(),
        kind = toOttoFileKind(),
        title = title?.takeIf { line -> line.isNotBlank() },
        path = path,
    )
}

internal fun OttoFile.toOttoFileKind(): OttoFileKind {
    return toOttoFileKind(name = name, mime = mime)
}

/** By the type the Mac gave, and by the extension when it gave none that says: a file is never opened by guessing from its content. */
internal fun toOttoFileKind(
    name: String,
    mime: String,
): OttoFileKind {
    val extension = name.substringAfterLast(delimiter = '.', missingDelimiterValue = "").lowercase()
    val type = mime.substringBefore(';').trim().lowercase()
    return when {
        type == MARKDOWN || extension in MarkdownExtensions -> OttoFileKind.Markdown
        type.startsWith(TEXT) || type in TextTypes || extension in TextExtensions -> OttoFileKind.Text
        type.startsWith(IMAGE) -> OttoFileKind.Image
        type == PDF || extension == PDF_EXTENSION -> OttoFileKind.Pdf
        else -> OttoFileKind.Other
    }
}

/** Bytes, KB or MB (1024 each), one decimal when there is one: "812 B", "2 KB", "1.5 MB". */
internal fun Long.toOttoFileSize(): String {
    return when {
        this < KB -> "$this B"
        this < MB -> "${tenths(unit = KB)} KB"
        else -> "${tenths(unit = MB)} MB"
    }
}

private fun Long.tenths(unit: Long): String {
    val tenths = this * TEN / unit
    return if (tenths % TEN == 0L) {
        (tenths / TEN).toString()
    } else {
        "${tenths / TEN}.${tenths % TEN}"
    }
}

private const val KB = 1024L
private const val MB = KB * KB
private const val TEN = 10L
private const val MARKDOWN = "text/markdown"
private const val TEXT = "text/"
private const val IMAGE = "image/"
private const val PDF = "application/pdf"
private const val PDF_EXTENSION = "pdf"
private val MarkdownExtensions = setOf("md", "markdown")
private val TextExtensions = setOf("txt", "log", "json", "csv", "tsv", "yaml", "yml", "toml", "xml", "ini", "conf")
private val TextTypes = setOf(
    "application/json",
    "application/xml",
    "application/yaml",
    "application/x-yaml",
    "application/toml",
)
