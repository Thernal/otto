package io.thernal.otto.features.sessions.impl.presentation.view.chat.recording.contract

sealed interface RecordingIntent {
    data class Record(
        val draft: String,
    ) : RecordingIntent

    /** Stops recording and has the Mac write it down. */
    data object Finish : RecordingIntent

    /** Stops recording and throws it away. */
    data object Drop : RecordingIntent
}
