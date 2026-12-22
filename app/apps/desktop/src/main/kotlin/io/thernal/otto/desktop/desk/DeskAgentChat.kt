package io.thernal.otto.desktop.desk

/** The chat of the agent that is open: its transcript, what is on its way, and how the last press ended. */
data class DeskAgentChat(
    val ref: DeskAgentRef? = null,
    /** Oldest first. */
    val lines: List<DeskAgentLine> = emptyList(),
    /** Names the next, older page; `null` when there is none. */
    val before: String? = null,
    val isLoaded: Boolean = false,
    /** Why the transcript could not be read, while nothing of it is shown. */
    val problem: String? = null,
    val isLoadingEarlier: Boolean = false,
    val isSending: Boolean = false,
    val isStopping: Boolean = false,
    /** A choice, Clear or Close is on its way to the daemon. */
    val isActing: Boolean = false,
    val notice: DeskNotice? = null,
    /** The answers given so far to an ask of several questions. */
    val answers: List<String> = emptyList(),
)
