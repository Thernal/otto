package io.thernal.otto.desktop.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay

/** How an agent's terminal is shown here: [spec] once it is found, [isOver] when it was looked for long enough to say so. */
internal class TermSearch(first: TermSpec?) {
    var spec by mutableStateOf(first)
    var isOver by mutableStateOf(false)
}

/**
 * The terminal [find] gives for what [keys] name. An agent just opened may be in the window before its pane is known, so
 * a miss is never kept: [find] is asked again until it answers, also after [TermSearch.isOver].
 */
@Composable
internal fun rememberTermSearch(vararg keys: Any?, find: () -> TermSpec?): TermSearch {
    val search = remember(*keys) { TermSearch(find()) }
    LaunchedEffect(search) {
        var misses = 0
        while (search.spec == null) {
            delay(AGAIN_MS)
            search.spec = find()
            if (++misses == MISSES_MOST) search.isOver = true
        }
    }
    return search
}

private const val AGAIN_MS = 250L

/** Ten seconds: a tmux that is slow to answer is not a window that is gone. */
private const val MISSES_MOST = 40
