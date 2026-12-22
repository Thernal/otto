package io.thernal.otto.desktop.home

import java.util.Base64

/**
 * Takes the clipboard sequences (OSC 52: `ESC ] 52 ; c ; <base64> BEL`) out of what a terminal prints and gives their
 * text to [onCopy]. tmux hands a selection to its terminal so, and JediTerm (3.76) drops it as unknown. A sequence may
 * come cut anywhere between two reads. One that asks for the clipboard (`?`) is taken out and never answered.
 */
internal class ClipboardSequences(private val onCopy: (String) -> Unit) {
    /** A sequence begun, as far as it came. */
    private val held = StringBuilder()
    private var isTooLong = false

    /** [text] without its clipboard sequences; the start of one is kept back until it is known what it is. */
    fun pass(text: CharSequence): String {
        val out = StringBuilder(text.length)
        text.forEach { char -> take(char, out) }
        return out.toString()
    }

    private fun take(char: Char, out: StringBuilder) {
        when {
            held.startsWith(START) -> takeInside(char)
            START.startsWith(held.toString() + char) -> held.append(char)
            else -> {
                out.append(held)
                held.clear()
                if (char == ESC) held.append(char) else out.append(char)
            }
        }
    }

    private fun takeInside(char: Char) {
        val isEnd = char == BEL || (char == '\\' && held.last() == ESC)
        when {
            isEnd -> {
                if (!isTooLong) copy(held.substring(START.length).removeSuffix(ESC.toString()))
                held.clear()
                isTooLong = false
            }
            held.length < MAX_LENGTH -> held.append(char)
            else -> {
                // Only its end is looked for from here on.
                isTooLong = true
                held.setLength(START.length)
                held.append(char)
            }
        }
    }

    private fun copy(body: String) {
        val text = runCatching { Base64.getDecoder().decode(body.substringAfter(';')).toString(Charsets.UTF_8) }.getOrNull()
        if (!text.isNullOrEmpty()) onCopy(text)
    }

    private companion object {
        const val ESC = '\u001b'
        const val BEL = '\u0007'
        const val START = "\u001b]52;"
        const val MAX_LENGTH = 16 * 1024 * 1024
    }
}
