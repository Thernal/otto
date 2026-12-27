package io.thernal.otto.desktop.layout

import io.thernal.otto.core.daemon.OttoInstance
import java.util.prefs.Preferences
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The window's frame between runs, in the user's preferences of this app, never under the daemon's `~/.config/otto`.
 * A change is written after [debounce] without another (with no [scope], at once), so a drag writes once.
 */
class DeskLayout(
    private val node: Preferences = Preferences.userRoot().node(NODE),
    private val scope: CoroutineScope? = null,
    private val debounce: Duration = DEBOUNCE,
) {
    /** The window's last frame, `null` before there is one. */
    var frame: WindowFrame? = load()
        private set

    private var pending: Job? = null

    fun saveFrame(frame: WindowFrame) {
        this.frame = frame
        pending?.cancel()
        pending = scope?.launch {
            delay(debounce)
            write()
        }
        if (scope == null) write()
    }

    /** Writes now what is waiting to be written. */
    fun flush() {
        pending?.cancel()
        pending = null
        write()
    }

    private fun load(): WindowFrame? = runCatching {
        node.getInt(FRAME_WIDTH, ABSENT).takeIf { it != ABSENT }?.let { width ->
            WindowFrame(
                x = node.getInt(FRAME_X, 0),
                y = node.getInt(FRAME_Y, 0),
                width = width,
                height = node.getInt(FRAME_HEIGHT, ABSENT),
                isMaximised = node.getBoolean(FRAME_MAXIMISED, false),
            )
        }
    }.getOrNull()

    private fun write() {
        val frame = frame ?: return
        runCatching {
            node.putInt(FRAME_X, frame.x)
            node.putInt(FRAME_Y, frame.y)
            node.putInt(FRAME_WIDTH, frame.width)
            node.putInt(FRAME_HEIGHT, frame.height)
            node.putBoolean(FRAME_MAXIMISED, frame.isMaximised)
            node.flush()
        }
    }

    private companion object {
        val NODE = "io/thernal/${OttoInstance.current.ownName}/desktop"
        const val ABSENT = -1
        const val FRAME_X = "frameX"
        const val FRAME_Y = "frameY"
        const val FRAME_WIDTH = "frameWidth"
        const val FRAME_HEIGHT = "frameHeight"
        const val FRAME_MAXIMISED = "frameMaximised"
        val DEBOUNCE = 300.milliseconds
    }
}
