package io.thernal.otto.core.designsystem.components.ot.terminal

import androidx.compose.animation.core.animate
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.abs
import kotlin.math.floor

/**
 * A swipe over a terminal that runs elsewhere. The text goes with the finger at once ([pull]), and [onScroll] tells its
 * computer by how many lines; a frame that shows the text moved takes that much off the pull, so the lines stay where
 * they are under the finger.
 */
@Stable
internal class OtTerminalWheel(
    private val onScroll: (lines: Int) -> Unit,
) {
    var lineHeight: Float = 1f

    /** How far the text was pulled and no frame shows yet, in lines; positive toward older ones. */
    var pull by mutableFloatStateOf(0f)
        private set

    /** Goes up with every pull and every frame that takes some off it. */
    var turns by mutableIntStateOf(0)
        private set

    /** Less than a line, so not told yet. */
    private var rest = 0f

    val state = ScrollableState { delta ->
        turn(lines = delta / lineHeight)
        delta
    }

    fun turn(lines: Float) {
        pull += lines
        rest += lines
        turns++
        val whole = rest.toInt()
        if (whole != 0) {
            rest -= whole
            onScroll(-whole)
        }
    }

    /** A frame shows the text [lines] further down; `null`: it shows another text. */
    fun moved(lines: Int?) {
        when {
            lines == null -> pull = 0f

            // What the program wrote meanwhile moves the text too, the other way.
            lines * pull > 0 -> {
                pull = if (abs(lines) >= abs(pull)) {
                    0f
                } else {
                    pull - lines
                }
                turns++
            }
        }
    }

    /** Back to where the last frame has it: there was nothing more that way. */
    suspend fun settle() {
        animate(initialValue = pull, targetValue = 0f) { value, _ -> pull = value }
        rest = 0f
    }

    /** The pull as far as it is drawn: over lines not known yet, some of the text stays in sight. */
    fun shift(past: OtTerminalPast): Float {
        val room = (past.moving - STAYS).coerceAtLeast(0)
        return pull.coerceIn(-maxOf(room, past.newer.size).toFloat(), maxOf(room, past.older.size).toFloat())
    }

    /** The lines in sight, by their place under the first moving one. */
    fun lines(past: OtTerminalPast): IntRange {
        val whole = floor(shift(past)).toInt()
        val shown = if (pull == 0f) {
            0 until past.moving
        } else {
            -whole - 1 until past.moving - whole
        }
        return maxOf(shown.first, -past.older.size)..minOf(shown.last, past.moving + past.newer.size - 1)
    }
}

/** [isScrolling]: a frame that shows what [onScroll] told may still come, however far its computer is. */
@Composable
internal fun rememberTerminalWheel(
    isScrolling: Boolean,
    onScroll: (lines: Int) -> Unit,
): OtTerminalWheel {
    val currentOnScroll by rememberUpdatedState(onScroll)
    val isAwaited by rememberUpdatedState(isScrolling)
    val wheel = remember { OtTerminalWheel(onScroll = { lines -> currentOnScroll(lines) }) }
    LaunchedEffect(wheel) {
        snapshotFlow { (wheel.state.isScrollInProgress || isAwaited) to wheel.turns }.collectLatest { (isPulled, _) ->
            if (!isPulled && wheel.pull != 0f) {
                delay(SETTLES_AFTER)
                wheel.settle()
            }
        }
    }
    return wheel
}

/** A pull no frame took is let go after this, in milliseconds: less than a line of it was not told at all. */
private const val SETTLES_AFTER = 150L

/** So many lines of the text stay in sight while the ones it uncovers are not known. */
private const val STAYS = 3
