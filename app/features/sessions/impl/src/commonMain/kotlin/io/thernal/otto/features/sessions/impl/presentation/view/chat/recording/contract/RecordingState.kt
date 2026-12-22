package io.thernal.otto.features.sessions.impl.presentation.view.chat.recording.contract

/** [Recording.before] and [Transcribing.before]: the draft as it was when recording began, the text goes after it. */
sealed interface RecordingState {
    data object Unavailable : RecordingState

    data object Idle : RecordingState

    data class Recording(
        val before: String,
    ) : RecordingState

    data class Transcribing(
        val before: String,
    ) : RecordingState
}
