package io.thernal.otto.features.sessions.impl.data.source

import io.thernal.otto.features.sessions.api.domain.model.Speech
import io.thernal.otto.core.platform.api.data.PlatformContext
import kotlinx.coroutines.flow.Flow

/** The platform's speech recognizer; [language] is a BCP 47 tag, `az-AZ`. */
interface SpeechLocalDataSource {
    val isAvailable: Boolean

    fun listen(language: String): Flow<Speech>
}

expect fun platformSpeechLocalDataSource(platformContext: PlatformContext): SpeechLocalDataSource
