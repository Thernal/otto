package io.thernal.otto.features.sessions.impl.presentation.view.group.contract

import io.thernal.otto.features.otto.api.domain.model.OttoSharedFile
import io.thernal.otto.features.otto.api.domain.model.OttoSharedPhoto
import io.thernal.otto.features.sessions.impl.presentation.view.group.model.GroupKey
import io.thernal.otto.features.sessions.impl.presentation.view.group.model.GroupReply
import io.thernal.otto.features.sessions.impl.presentation.view.group.notes.contract.GroupNotesIntent

sealed interface GroupIntent {
    data class Select(
        val sessionId: String,
    ) : GroupIntent

    /** The agent [sessionId] is called [name] everywhere; blank: by its own title again. */
    data class Rename(
        val sessionId: String,
        val name: String,
    ) : GroupIntent

    data class Press(
        val key: GroupKey,
    ) : GroupIntent

    /** What the keyboard wrote, a line feed for its Enter. */
    data class Type(
        val text: String,
    ) : GroupIntent

    data class Paste(
        val text: String,
    ) : GroupIntent

    /** A photo or a file goes into the shown terminal's prompt. */
    data class AttachPhoto(
        val photo: OttoSharedPhoto,
    ) : GroupIntent

    data class AttachFile(
        val file: OttoSharedFile,
    ) : GroupIntent

    /** Something about the comments on what the shown agent said. */
    data class Note(
        val intent: GroupNotesIntent,
    ) : GroupIntent

    /** Ctrl is held for the next character, or let go. */
    data object HoldCtrl : GroupIntent

    data object HoldAlt : GroupIntent

    /** The last [lines] lines of the shown terminal, to scroll through. */
    data class LookBack(
        val lines: Int,
    ) : GroupIntent

    /** The terminal's text by so many lines at its computer; negative toward older ones. */
    data class Scroll(
        val steps: Int,
    ) : GroupIntent

    /** Back to the end, after looking further up. */
    data object ScrollToEnd : GroupIntent

    /** The cells the phone has for the terminal. */
    data class Resize(
        val cols: Int,
        val rows: Int,
    ) : GroupIntent

    data class ResizeText(
        val size: Float,
    ) : GroupIntent

    data class Answer(
        val reply: GroupReply,
    ) : GroupIntent
}
