package io.thernal.otto.features.sessions.impl.presentation.view.group.notes.contract

sealed interface GroupNotesIntent {
    /** The terminal of another session is shown, `null` for none. */
    data class Show(
        val sessionId: String?,
    ) : GroupNotesIntent

    /** Its screen was drawn anew: it may have said more. */
    data object Drawn : GroupNotesIntent

    /** A tap on a line comments on it from now on, or no more. */
    data object Choose : GroupNotesIntent

    data class Write(
        val line: Int,
    ) : GroupNotesIntent

    /** The comment being written goes to a line above or below, over those that have one. */
    data class Move(
        val by: Int,
    ) : GroupNotesIntent

    data class Type(
        val text: String,
    ) : GroupNotesIntent

    /** The comment being written is kept, to be sent with the others; an empty one goes. */
    data object Keep : GroupNotesIntent

    data class Delete(
        val line: Int,
    ) : GroupNotesIntent

    data class TypeWords(
        val text: String,
    ) : GroupNotesIntent

    data object List : GroupNotesIntent

    data class SendOne(
        val line: Int,
    ) : GroupNotesIntent

    data object SendAll : GroupNotesIntent
}
