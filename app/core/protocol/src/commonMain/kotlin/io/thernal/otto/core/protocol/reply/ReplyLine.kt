package io.thernal.otto.core.protocol.reply

/** A line of what an agent said: [raw] as it wrote it, which is what a comment quotes, and [text] as a terminal shows it, bare. */
data class ReplyLine(
    val raw: String,
    val text: String,
)
