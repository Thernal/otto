package io.thernal.otto.desktop.desk

import java.io.File

/** A file the owner puts on the next message: dropped, pasted or picked, not sent yet. */
sealed interface DeskOutgoing {
    val name: String
    val size: Long

    fun bytes(): ByteArray

    /** A file on this Mac. */
    data class OnDisk(val file: File) : DeskOutgoing {
        override val name: String
            get() = file.name
        override val size: Long
            get() = file.length()

        override fun bytes(): ByteArray = file.readBytes()
    }

    /** An image pasted or dropped as a picture, as PNG. */
    class Picture(override val name: String, private val png: ByteArray) : DeskOutgoing {
        override val size: Long
            get() = png.size.toLong()

        override fun bytes(): ByteArray = png
    }
}
