package io.thernal.otto.features.sessions.api.domain.model

/** What the recognizer has heard so far, the whole of it each time; [isFinal] once it stopped listening. */
data class Speech(
    val text: String,
    val isFinal: Boolean,
)
