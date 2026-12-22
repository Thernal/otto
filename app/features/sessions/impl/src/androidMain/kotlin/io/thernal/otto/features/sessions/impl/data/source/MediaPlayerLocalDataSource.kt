package io.thernal.otto.features.sessions.impl.data.source

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import io.thernal.otto.core.domain.failure.Failure
import io.thernal.otto.core.platform.api.data.PlatformContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

actual fun platformPlayerLocalDataSource(platformContext: PlatformContext): PlayerLocalDataSource {
    return MediaPlayerLocalDataSource(context = platformContext.context)
}

/** One [MediaPlayer] a sound, from a file in the app's cache deleted once played; called on the main thread. */
internal class MediaPlayerLocalDataSource(
    private val context: Context,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) : PlayerLocalDataSource {
    override val isAvailable: Boolean = true

    override suspend fun play(bytes: ByteArray) {
        val file = withContext(dispatcher) {
            File.createTempFile(FILE_PREFIX, FILE_SUFFIX, context.cacheDir).apply { writeBytes(bytes) }
        }
        val player = MediaPlayer()
        try {
            player.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
            )
            player.setDataSource(file.absolutePath)
            suspendCancellableCoroutine<Unit> { continuation ->
                player.setOnPreparedListener { prepared -> prepared.start() }
                player.setOnCompletionListener { continuation.resume(Unit) }
                player.setOnErrorListener { _, what, extra ->
                    continuation.resumeWithException(Failure(message = "The phone could not play it ($what, $extra)"))
                    true
                }
                player.prepareAsync()
            }
        } catch (error: IOException) {
            throw Failure(message = "The phone could not play it", cause = error)
        } finally {
            player.release()
            file.delete()
        }
    }
}

private const val FILE_PREFIX = "speech"
private const val FILE_SUFFIX = ".m4a"
