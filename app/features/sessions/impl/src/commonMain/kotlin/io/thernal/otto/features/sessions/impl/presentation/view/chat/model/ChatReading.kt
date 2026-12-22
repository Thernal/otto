package io.thernal.otto.features.sessions.impl.presentation.view.chat.model

/** Where one of Claude's messages is in being read aloud: not, the Mac saying it, or playing. */
enum class ChatReading {
    Idle,
    Fetching,
    Playing,
}
