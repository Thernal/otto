package io.thernal.otto.features.sessions.impl.data.source

import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import io.thernal.otto.core.domain.failure.Failure
import io.thernal.otto.core.platform.api.data.PlatformContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

actual fun platformRecorderLocalDataSource(platformContext: PlatformContext): RecorderLocalDataSource {
    return MediaRecorderLocalDataSource(context = platformContext.context)
}

/** One [MediaRecorder] a recording, into the app's cache, deleted once read; called on the main thread. */
internal class MediaRecorderLocalDataSource(
    private val context: Context,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) : RecorderLocalDataSource {
    private var recorder: MediaRecorder? = null
    private var startedAt = 0L

    private val file: File
        get() = File(context.cacheDir, FILE)

    override val isAvailable: Boolean
        get() = context.packageManager.hasSystemFeature(PackageManager.FEATURE_MICROPHONE)

    // MediaRecorder says a microphone it cannot have — taken, or not allowed — with a bare RuntimeException.
    @Suppress("TooGenericExceptionCaught")
    override fun start() {
        cancel()
        val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        try {
            recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            recorder.setAudioSamplingRate(SAMPLE_RATE)
            recorder.setAudioChannels(1)
            recorder.setAudioEncodingBitRate(BIT_RATE)
            recorder.setOutputFile(file.absolutePath)
            recorder.prepare()
            recorder.start()
        } catch (error: RuntimeException) {
            recorder.release()
            throw Failure(message = "The microphone could not be had", cause = error)
        } catch (error: IOException) {
            recorder.release()
            throw Failure(message = "The microphone could not be had", cause = error)
        }
        this.recorder = recorder
        startedAt = SystemClock.elapsedRealtime()
    }

    override suspend fun stop(): RecordedAudio? {
        val recorder = recorder ?: return null
        this.recorder = null
        val durationMs = SystemClock.elapsedRealtime() - startedAt
        val isRecorded = stopped(recorder)
        return withContext(dispatcher) {
            val bytes = file.takeIf { isRecorded }?.readBytes()
            file.delete()
            bytes?.let { RecordedAudio(bytes = it, durationMs = durationMs) }
        }
    }

    override fun cancel() {
        val recorder = recorder ?: return
        this.recorder = null
        stopped(recorder)
        file.delete()
    }

    /** `stop` throws when nothing was recorded yet: a tap and a release. */
    private fun stopped(recorder: MediaRecorder): Boolean {
        val isRecorded = try {
            recorder.stop()
            true
        } catch (
            @Suppress("SwallowedException") nothing: RuntimeException,
        ) {
            false
        }
        recorder.release()
        return isRecorded
    }
}

private const val FILE = "recording.m4a"
private const val SAMPLE_RATE = 16_000
private const val BIT_RATE = 32_000
