package io.thernal.otto.core.designsystem.components.thread

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch

/**
 * A chat list laid out from the bottom (`reverseLayout`, the newest line at index 0) kept at its newest line, as a
 * messenger does: [unseen] counts the lines that came while the reader was scrolled up to read, [jump] takes them
 * down to the newest.
 */
@Stable
class ThreadFollow internal constructor(
    private val listState: LazyListState,
    private val scope: CoroutineScope,
) {
    var unseen: Int by mutableIntStateOf(0)
        internal set

    fun jump() {
        unseen = 0
        scope.launch { listState.animateScrollToItem(index = 0) }
    }
}

/**
 * Follows [listState]'s newest line: when [newestKey] changes, a reader at the bottom (or whose own line [isNewestOwn]
 * it is) is kept there; one scrolled up stays put and the lines that came are counted, [lineCount] being how many
 * lines there are. A row under the newest line ([hasTail], the typing dots) is shown as it appears to a reader at the
 * bottom. Older lines loaded above move nothing.
 */
@Composable
fun rememberThreadFollow(
    listState: LazyListState,
    newestKey: Any?,
    isNewestOwn: Boolean,
    lineCount: Int,
    hasTail: Boolean,
): ThreadFollow {
    val scope = rememberCoroutineScope()
    val follow = remember(listState) { ThreadFollow(listState = listState, scope = scope) }
    var known by remember { mutableStateOf(newestKey to lineCount) }

    // Runs as the change is applied, before the list measures it: the index read is still where the reader was.
    DisposableEffect(newestKey, hasTail, lineCount) {
        val (knownKey, knownCount) = known
        val isAtBottom = listState.firstVisibleItemIndex == 0
        if (newestKey != knownKey && knownKey != null) {
            if (isAtBottom || isNewestOwn) {
                listState.requestScrollToItem(index = 0)
                follow.unseen = 0
            } else {
                follow.unseen += (lineCount - knownCount).coerceAtLeast(minimumValue = 1)
            }
        } else if (hasTail && isAtBottom) {
            listState.requestScrollToItem(index = 0)
        }
        known = newestKey to lineCount
        onDispose {}
    }
    LaunchedEffect(listState) {
        snapshotFlow { listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0 }
            .filter { isAtBottom -> isAtBottom }
            .collect { follow.unseen = 0 }
    }
    return follow
}
