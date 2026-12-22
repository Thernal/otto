package io.thernal.otto.desktop.layout

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The one holder of the window's layout: the sidebar's width and rail, the Otto column's width and fold, the
 * window's frame and the dismissed tip. A pane's width of `null` is its default. Every change is written to [store] after
 * [debounce] without another (with no [scope], at once), so a drag writes once. The toggles are plain functions —
 * [toggleSidebar], [toggleChat], [resetLayout] — for a menu or a key to call.
 */
class DeskLayout(
    private val store: LayoutStore,
    private val scope: CoroutineScope? = null,
    private val debounce: Duration = DEBOUNCE,
) {
    private val saved = store.load()

    /** The sidebar's remembered width, `null` for the default. */
    var sidebarWidth: Dp? by mutableStateOf(saved.sidebarWidth?.dp)
        private set

    var isRail: Boolean by mutableStateOf(saved.isRail)
        private set

    /** The Otto column's remembered width, `null` for the default. */
    var chatWidth: Dp? by mutableStateOf(saved.chatWidth?.dp)
        private set

    var isChatCollapsed: Boolean by mutableStateOf(saved.isChatCollapsed)
        private set

    private var isDraggingSidebar = false
    private var sidebarBeforeDrag: Dp? = null

    /** The window's last frame, `null` before there is one. */
    var frame: WindowFrame? = saved.frame
        private set

    /** The first-run tip was dismissed. */
    var isTipDismissed: Boolean by mutableStateOf(saved.isTipDismissed)
        private set

    /** The folders and parent agents the column holds folded. */
    var folded: Set<String> by mutableStateOf(saved.folded)
        private set

    /** The names this desktop gave folders, by the folder's key. */
    var folderNames: Map<String, String> by mutableStateOf(saved.folderNames)
        private set

    /** By agent key, the end of its last turn whose chat the owner looked at. */
    var finishedSeen: Map<String, Long> by mutableStateOf(saved.finishedSeen)
        private set

    private var pending: Job? = null

    fun toggleFold(key: String) {
        folded = if (key in folded) folded - key else folded + key
        changed()
    }

    /** Folds every one of [keys] away, or opens every one ([isFolded] false); the others keep theirs. */
    fun setFolded(keys: Set<String>, isFolded: Boolean) {
        folded = if (isFolded) folded + keys else folded - keys
        changed()
    }

    /** Names the folder [key]; a `null` name gives it back the computer's. */
    fun renameFolder(key: String, name: String?) {
        folderNames = if (name == null) folderNames - key else folderNames + (key to name)
        changed()
    }

    /**
     * The owner looked at the chat of [key] whose last turn ended [at]: it is no longer marked finished. Only the agents
     * in [live] are kept, so the agents gone are forgotten.
     */
    fun seeFinished(key: String, at: Long, live: Set<String>) {
        if ((finishedSeen[key] ?: 0L) >= at) {
            return
        }
        finishedSeen = finishedSeen.filterKeys { it in live } + (key to at)
        changed()
    }

    fun toggleSidebar() {
        isRail = !isRail
        changed()
    }

    fun toggleChat() {
        isChatCollapsed = !isChatCollapsed
        changed()
    }

    /** Opens the Otto column when it is folded. */
    fun expandChat() {
        if (isChatCollapsed) {
            toggleChat()
        }
    }

    /** The panes back to their defaults; the window's frame stays. */
    fun resetLayout() {
        sidebarWidth = null
        isRail = false
        chatWidth = null
        isChatCollapsed = false
        changed()
    }

    /**
     * The sidebar's border dragged to [raw] wide in a window [window] wide, with the Otto column [chat] wide. A drag
     * that ends on the rail keeps the width the sidebar had when the drag began, not the narrowest one it passed.
     */
    fun dragSidebar(raw: Dp, window: Dp, chat: Dp) {
        if (!isDraggingSidebar) {
            isDraggingSidebar = true
            sidebarBeforeDrag = sidebarWidth
        }
        val choice = DeskPanes.sidebarDrag(raw, ceiling = window - DeskPanes.MainMin - chat)
        isRail = choice.isRail
        sidebarWidth = if (choice.isRail) sidebarBeforeDrag else choice.width
        changed()
    }

    /** The sidebar's drag let go. */
    fun endSidebarDrag() {
        isDraggingSidebar = false
    }

    /** The Otto column's border dragged to [raw] wide in a window [window] wide, with the sidebar [sidebar] wide. */
    fun dragChat(raw: Dp, window: Dp, sidebar: Dp) {
        chatWidth = DeskPanes.chatDrag(raw, ceiling = window - DeskPanes.MainMin - sidebar)
        isChatCollapsed = false
        changed()
    }

    fun resetSidebar() {
        sidebarWidth = null
        isRail = false
        changed()
    }

    fun resetChat() {
        chatWidth = null
        isChatCollapsed = false
        changed()
    }

    fun dismissTip() {
        isTipDismissed = true
        changed()
    }

    fun showTips() {
        isTipDismissed = false
        changed()
    }

    fun saveFrame(frame: WindowFrame) {
        this.frame = frame
        changed()
    }

    /** Writes now what is waiting to be written. */
    fun flush() {
        pending?.cancel()
        pending = null
        store.save(snapshot())
    }

    private fun changed() {
        val target = scope
        if (target == null) {
            store.save(snapshot())
            return
        }
        val layout = snapshot()
        pending?.cancel()
        pending = target.launch {
            delay(debounce)
            store.save(layout)
        }
    }

    private fun snapshot() = StoredLayout(
        sidebarWidth = sidebarWidth?.value?.toInt(),
        isRail = isRail,
        chatWidth = chatWidth?.value?.toInt(),
        isChatCollapsed = isChatCollapsed,
        frame = frame,
        isTipDismissed = isTipDismissed,
        folded = folded,
        folderNames = folderNames,
        finishedSeen = finishedSeen,
    )

    private companion object {
        val DEBOUNCE = 300.milliseconds
    }
}
