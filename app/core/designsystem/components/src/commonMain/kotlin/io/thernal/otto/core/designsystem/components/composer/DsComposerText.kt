package io.thernal.otto.core.designsystem.components.composer

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue

/**
 * The composer's text: the field keeps it, the caller mirrors it. The keyboard's edits land in [field] at once; the
 * caller's text, which comes back through its state a frame or more later, moves the field only when the caller
 * changed it itself — cleared after a send, a draft put back. Taking the caller's late text instead hands the
 * keyboard a shorter text than it typed, which restarts its input, and the words typed so far are lost. [sent] are
 * the texts handed to the caller that it has not shown back yet, oldest first; [seen] is the caller's text last
 * looked at.
 */
@Immutable
internal data class DsComposerText(
    val field: TextFieldValue,
    val seen: String,
    val sent: List<String> = emptyList(),
) {
    /** The keyboard's [next] value; when its text changed, that text is on its way to the caller. */
    fun edited(next: TextFieldValue): DsComposerText {
        return if (next.text == field.text) {
            copy(field = next)
        } else {
            copy(field = next, sent = (sent + next.text).takeLast(SENT_KEPT))
        }
    }

    /** The caller's [text]: its echo of what was sent leaves the field as it is; any other text replaces it. */
    fun caller(text: String): DsComposerText {
        val echo = sent.indexOf(text)
        return when {
            text == seen -> this
            text == field.text -> copy(seen = text, sent = emptyList())
            echo >= 0 -> copy(seen = text, sent = sent.drop(echo + 1))
            else -> of(text = text)
        }
    }

    companion object {
        /** Texts still waiting for the caller's echo: a caller that never echoes — a preview — keeps no more. */
        private const val SENT_KEPT = 64

        /** [text] with the cursor at its end. */
        fun of(text: String): DsComposerText {
            return DsComposerText(field = TextFieldValue(text = text, selection = TextRange(text.length)), seen = text)
        }
    }
}
