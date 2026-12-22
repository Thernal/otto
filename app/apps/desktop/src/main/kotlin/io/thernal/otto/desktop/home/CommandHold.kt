package io.thernal.otto.desktop.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalWindowInfo
import io.thernal.otto.core.daemon.HostOs
import io.thernal.otto.core.designsystem.components.ot.LocalOtKeyHints
import java.awt.event.KeyEvent
import kotlinx.coroutines.delay

/**
 * The command key held down alone: the window then shows the key of everything on it. A key pressed with it, or a click
 * (rows are picked together that way), ends it until the command key is pressed again.
 */
@Stable
class CommandHold(os: HostOs = HostOs.current) {
    private val commandKey = if (os == HostOs.MacOs) {
        KeyEvent.VK_META
    } else {
        KeyEvent.VK_CONTROL
    }

    var isHeld by mutableStateOf(false)
        private set
    private var isDown = false

    /** Hears a key of the window, whoever it is for. */
    fun hear(event: KeyEvent) {
        val isCommand = event.keyCode == commandKey
        when {
            event.id == KeyEvent.KEY_RELEASED && isCommand -> release()

            event.id == KeyEvent.KEY_PRESSED && isCommand -> {
                // A key held down repeats: only its first press counts.
                if (!isDown) {
                    isDown = true
                    isHeld = true
                }
            }

            event.id == KeyEvent.KEY_PRESSED && event.keyCode !in modifiers -> use()
        }
    }

    /** The command key was for something: no keys until it is pressed again. */
    fun use() {
        isHeld = false
    }

    /** The key is up, or the window lost the keyboard and will not hear it go up. */
    fun release() {
        isDown = false
        isHeld = false
    }

    private companion object {
        val modifiers = setOf(KeyEvent.VK_SHIFT, KeyEvent.VK_ALT, KeyEvent.VK_CONTROL, KeyEvent.VK_META, KeyEvent.VK_ALT_GRAPH)
    }
}

/** Shows the window's keys a moment after [hold] begins, so ⌘C does not flash them; [isOff] while keys do nothing. */
@Composable
fun KeyHintsOnHold(
    hold: CommandHold,
    isOff: Boolean,
) {
    val hints = LocalOtKeyHints.current ?: return
    val isWindowFocused = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(isWindowFocused) {
        if (!isWindowFocused) {
            hold.release()
        }
    }
    LaunchedEffect(hints, hold.isHeld, isOff) {
        if (hold.isHeld && !isOff) {
            delay(HOLD_MS)
            hints.isShown = true
        } else {
            hints.isShown = false
        }
    }
}

private const val HOLD_MS = 250L
