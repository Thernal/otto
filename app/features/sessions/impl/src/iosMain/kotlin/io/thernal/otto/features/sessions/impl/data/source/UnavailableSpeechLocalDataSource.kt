package io.thernal.otto.features.sessions.impl.data.source

import io.thernal.otto.features.sessions.api.domain.model.Speech
import io.thernal.otto.core.platform.api.data.PlatformContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

actual fun platformSpeechLocalDataSource(platformContext: PlatformContext): SpeechLocalDataSource {
    return UnavailableSpeechLocalDataSource()
}

/** iOS has no recognizer here yet: its speech goes to the Mac's whisper later (phase 7). */
internal class UnavailableSpeechLocalDataSource : SpeechLocalDataSource {
    override val isAvailable: Boolean = false

    override fun listen(language: String): Flow<Speech> {
        return emptyFlow()
    }
}
