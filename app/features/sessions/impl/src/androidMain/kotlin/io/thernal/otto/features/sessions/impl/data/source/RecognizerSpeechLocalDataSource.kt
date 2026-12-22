package io.thernal.otto.features.sessions.impl.data.source

import io.thernal.otto.features.sessions.api.domain.model.Speech
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import io.thernal.otto.core.domain.failure.Failure
import io.thernal.otto.core.platform.api.data.PlatformContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn

actual fun platformSpeechLocalDataSource(platformContext: PlatformContext): SpeechLocalDataSource {
    return RecognizerSpeechLocalDataSource(context = platformContext.context)
}

/**
 * The phone's own recognizer, Google's on most: one [SpeechRecognizer] for each listening, destroyed when its
 * collection ends. It is made and called on the main thread only.
 */
internal class RecognizerSpeechLocalDataSource(
    private val context: Context,
) : SpeechLocalDataSource {
    override val isAvailable: Boolean
        get() = SpeechRecognizer.isRecognitionAvailable(context)

    override fun listen(language: String): Flow<Speech> {
        return callbackFlow {
            val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
            recognizer.setRecognitionListener(Listener(channel = this, language = language))
            recognizer.startListening(
                Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
                    .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                    .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, SILENCE_MILLIS),
            )
            awaitClose { recognizer.destroy() }
        }.flowOn(Dispatchers.Main)
    }
}

/** Partial results are the whole utterance so far; nothing heard ends with what was, not with a failure. */
private class Listener(
    private val channel: ProducerScope<Speech>,
    private val language: String,
) : RecognitionListener {
    private var heard = ""

    override fun onPartialResults(partialResults: Bundle) {
        val text = partialResults.text() ?: return
        heard = text
        channel.trySend(Speech(text = text, isFinal = false))
    }

    override fun onResults(results: Bundle) {
        channel.trySend(Speech(text = results.text() ?: heard, isFinal = true))
        channel.close()
    }

    override fun onError(error: Int) {
        if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
            channel.trySend(Speech(text = heard, isFinal = true))
            channel.close()
        } else {
            channel.close(Failure(message = reason(error)))
        }
    }

    override fun onReadyForSpeech(params: Bundle) {}

    override fun onBeginningOfSpeech() {}

    override fun onRmsChanged(rmsdB: Float) {}

    override fun onBufferReceived(buffer: ByteArray) {}

    override fun onEndOfSpeech() {}

    override fun onEvent(
        eventType: Int,
        params: Bundle,
    ) {}

    private fun Bundle.text(): String? {
        return getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.takeIf(String::isNotBlank)
    }

    private fun reason(error: Int): String {
        return when (error) {
            SpeechRecognizer.ERROR_NETWORK,
            SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
            SpeechRecognizer.ERROR_SERVER,
            SpeechRecognizer.ERROR_SERVER_DISCONNECTED,
            -> "the recognizer could not be reached"

            SpeechRecognizer.ERROR_AUDIO -> "the microphone could not be read"

            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "the microphone is not allowed"

            SpeechRecognizer.ERROR_RECOGNIZER_BUSY, SpeechRecognizer.ERROR_TOO_MANY_REQUESTS -> "the recognizer is busy"

            SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ->
                "the recognizer has no $language"

            else -> "the recognizer failed ($error)"
        }
    }
}

/** A pause to think is not the end: recognizers that honour it wait this long (the default is about a second). */
private const val SILENCE_MILLIS = 3_000L
