package io.thernal.otto.desktop.layout

/**
 * What the app keeps between runs: the layout (a width of `null` is the pane's default), the tip, the folds, the
 * folders' names and the finished turns looked at.
 */
data class StoredLayout(
    val sidebarWidth: Int? = null,
    val isRail: Boolean = false,
    val chatWidth: Int? = null,
    val isChatCollapsed: Boolean = false,
    val frame: WindowFrame? = null,
    /** The first-run tip was dismissed. */
    val isTipDismissed: Boolean = false,
    /** The folders and parent agents of the column that are folded away, by key. */
    val folded: Set<String> = emptySet(),
    /** The names this desktop gave folders, by the folder's key. */
    val folderNames: Map<String, String> = emptyMap(),
    /** By agent key, the end of its last turn whose chat the owner looked at. */
    val finishedSeen: Map<String, Long> = emptyMap(),
)
