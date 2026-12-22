package io.thernal.otto.features.sessions.impl.data.repository

import io.thernal.otto.core.domain.failure.Failure
import io.thernal.otto.core.storage.api.data.SoundInput
import io.thernal.otto.core.storage.api.data.SoundPreferences
import io.thernal.otto.features.sessions.impl.data.source.SpeechLocalDataSource
import io.thernal.otto.features.sessions.api.domain.model.Speech
import io.thernal.otto.features.sessions.impl.domain.repository.SpeechRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

/** Listens in the language the owner chose in Settings → Sound, read when the listening starts. */
class SpeechRepositoryImpl(
    private val speechLocalDataSource: SpeechLocalDataSource,
    private val soundPreferences: SoundPreferences,
) : SpeechRepository {
    override val isAvailable: Boolean
        get() = speechLocalDataSource.isAvailable

    override fun listen(): Flow<Speech> {
        return flow { emit(soundPreferences.observe().first().language) }
            .flatMapLatest { language -> speechLocalDataSource.listen(language = language) }
            .catch { error -> throw Failure.of(error) }
    }

    override fun input(): Flow<SoundInput> {
        return soundPreferences.observe().map { settings -> settings.input }.distinctUntilChanged()
    }
}
