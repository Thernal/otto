package io.thernal.otto.core.protocol

/**
 * A file sent with a message to Otto, kept on Otto's Mac at [path]. The daemon names it in the message's text as a
 * line of its own, `[attached file <name>: <path>]` (`, on the Mac <mac>` when it lives on another Mac), so the agent
 * reads the path as it is; the apps draw the line as the file's bubble.
 */
data class ChatAttachment(
    val name: String,
    val path: String,
) {
    val isImage: Boolean
        get() = name.substringAfterLast(delimiter = '.', missingDelimiterValue = "").lowercase() in IMAGES

    /** The line of the message's text that names it, as the daemon writes it. */
    fun line(): String = "$OPEN$name: $path$CLOSE"

    companion object {
        /** [text] without its attachment lines, and the attachments it names, in order. */
        fun split(text: String): Pair<String, List<ChatAttachment>> {
            val attachments = mutableListOf<ChatAttachment>()
            val rest = text.lines().filter { line ->
                val found = LINE.matchEntire(line.trim())
                found?.let { attachments += ChatAttachment(name = it.groupValues[1], path = it.groupValues[2]) }
                found == null
            }
            return rest.joinToString(separator = "\n").trim() to attachments
        }

        /** [text] with [attachments] after it, each a paragraph of its own, as the daemon adds them. */
        fun join(
            text: String,
            attachments: List<ChatAttachment>,
        ): String {
            return text.trim() + attachments.joinToString(separator = "") { attachment -> "\n\n" + attachment.line() }
        }
    }
}

private const val OPEN = "[attached file "
private const val CLOSE = "]"
private val LINE = Regex("^\\[attached file (.+?): (/[^\\]]+?)(?:, on the Mac [^\\]]+)?]$")
private val IMAGES = setOf("png", "jpg", "jpeg", "gif", "webp", "heic", "bmp", "tiff")
