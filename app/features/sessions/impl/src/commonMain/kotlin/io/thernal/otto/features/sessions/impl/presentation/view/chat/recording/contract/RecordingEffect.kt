package io.thernal.otto.features.sessions.impl.presentation.view.chat.recording.contract

sealed interface RecordingEffect {
    data class Written(
        val draft: String,
    ) : RecordingEffect

    data class Failed(
        val reason: String,
    ) : RecordingEffect
}
