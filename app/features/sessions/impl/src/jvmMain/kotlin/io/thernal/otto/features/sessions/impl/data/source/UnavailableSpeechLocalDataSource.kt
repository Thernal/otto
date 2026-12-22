package io.thernal.otto.features.sessions.impl.data.source

import io.thernal.otto.core.platform.api.data.PlatformContext
import io.thernal.otto.features.sessions.api.domain.model.Speech
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

actual fun platformSpeechLocalDataSource(platformContext: PlatformContext): SpeechLocalDataSource {
    return UnavailableSpeechLocalDataSource()
}

/** The desktop has no recognizer of its own: macOS's dictation types into any field. */
internal class UnavailableSpeechLocalDataSource : SpeechLocalDataSource {
    override val isAvailable: Boolean = false

    override fun listen(language: String): Flow<Speech> {
        return emptyFlow()
    }
}
