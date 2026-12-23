package io.thernal.otto.features.sessions.impl.presentation.view.group.mapper

import io.thernal.otto.core.designsystem.components.ot.terminal.OtTerminalFrame
import io.thernal.otto.features.sessions.api.domain.model.AgentScreen
import io.thernal.otto.features.sessions.impl.presentation.view.group.model.GroupKey

internal fun AgentScreen.toTerminalFrame(): OtTerminalFrame {
    return OtTerminalFrame(
        text = text,
        cols = cols,
        rows = rows,
        cursor = cursor?.let { cursor -> OtTerminalFrame.Cursor(x = cursor.x, y = cursor.y) },
        back = back,
    )
}

/** The text as a terminal sends it with Ctrl or Alt held for its first character. */
internal fun String.withHeld(
    isCtrl: Boolean,
    isAlt: Boolean,
): String {
    val first = firstOrNull() ?: return this
    val typed = when {
        !isCtrl -> this
        first.lowercaseChar() in 'a'..'z' -> (first.lowercaseChar().code and CTRL_MASK).toChar() + drop(1)
        first in CONTROLS -> (first.code and CTRL_MASK).toChar() + drop(1)
        else -> this
    }
    return if (isAlt) {
        ALT + typed
    } else {
        typed
    }
}

/** What was typed since the field held [before]: a Backspace for each character taken back, then the new ones. */
internal fun String.typedSince(before: String): String {
    // Never the half of a character that is written as two.
    val kept = before.commonPrefixWith(this).length.let { same ->
        if (same > 0 && before[same - 1].isHighSurrogate()) {
            same - 1
        } else {
            same
        }
    }
    val taken = before.drop(kept).count { char -> !char.isLowSurrogate() }
    return GroupKey.Backspace.sent.repeat(taken) + drop(kept)
}

/** Whether the line the cursor is on asks for a secret: what is typed there is not shown. */
internal fun OtTerminalFrame.asksSecret(): Boolean {
    val line = cursor?.let { cursor -> text.lineSequence().elementAtOrNull(cursor.y) }
    return line != null && Secret.containsMatchIn(line)
}

private val Secret = Regex(
    pattern = "pass(word|phrase|code)|\\bpin\\b|\\botp\\b|token:",
    option = RegexOption.IGNORE_CASE,
)
private const val ALT = "\u001b"
private const val CTRL_MASK = 0x1F
private const val CONTROLS = "[\\]^_"
