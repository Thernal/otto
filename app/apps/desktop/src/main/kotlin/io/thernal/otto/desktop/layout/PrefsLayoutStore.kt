package io.thernal.otto.desktop.layout

import java.util.prefs.Preferences

/** The layout in the user's preferences of this app, never under the daemon's `~/.config/otto`. */
class PrefsLayoutStore(
    private val node: Preferences = Preferences.userRoot().node(NODE),
) : LayoutStore {
    override fun load(): StoredLayout {
        return runCatching {
            StoredLayout(
                sidebarWidth = node.getInt(SIDEBAR, ABSENT).takeIf { it != ABSENT },
                isRail = node.getBoolean(RAIL, false),
                chatWidth = node.getInt(CHAT, ABSENT).takeIf { it != ABSENT },
                isChatCollapsed = node.getBoolean(CHAT_COLLAPSED, false),
                frame = node.getInt(FRAME_WIDTH, ABSENT).takeIf { it != ABSENT }?.let { width ->
                    WindowFrame(
                        x = node.getInt(FRAME_X, 0),
                        y = node.getInt(FRAME_Y, 0),
                        width = width,
                        height = node.getInt(FRAME_HEIGHT, ABSENT),
                        isMaximised = node.getBoolean(FRAME_MAXIMISED, false),
                    )
                },
                isTipDismissed = node.getBoolean(TIP_DISMISSED, false),
                folded = node.get(FOLDED, "").split(SEPARATOR).filter { it.isNotEmpty() }.toSet(),
                folderNames = node.get(FOLDER_NAMES, "").split(SEPARATOR).mapNotNull { line ->
                    val at = line.indexOf(NAME_SEPARATOR)
                    if (at <= 0) null else line.substring(0, at) to line.substring(at + 1)
                }.toMap(),
                finishedSeen = node.get(FINISHED_SEEN, "").split(SEPARATOR).mapNotNull { line ->
                    val at = line.indexOf(NAME_SEPARATOR)
                    val time = if (at <= 0) null else line.substring(at + 1).toLongOrNull()
                    time?.let { line.substring(0, at) to it }
                }.toMap(),
            )
        }.getOrDefault(StoredLayout())
    }

    override fun save(layout: StoredLayout) {
        runCatching {
            node.putOrRemove(SIDEBAR, layout.sidebarWidth)
            node.putBoolean(RAIL, layout.isRail)
            node.putOrRemove(CHAT, layout.chatWidth)
            node.putBoolean(CHAT_COLLAPSED, layout.isChatCollapsed)
            node.putBoolean(TIP_DISMISSED, layout.isTipDismissed)
            // One preference holds a limited length: the folds past it are forgotten.
            node.put(FOLDED, layout.folded.joinToString(SEPARATOR).take(Preferences.MAX_VALUE_LENGTH))
            // A line per folder, its key and its name; one cut short by the length would be half a name, so it goes.
            val names = layout.folderNames.map { (key, name) -> "$key$NAME_SEPARATOR$name" }
            node.put(FOLDER_NAMES, names.fold("") { kept, line ->
                val next = if (kept.isEmpty()) line else "$kept$SEPARATOR$line"
                if (next.length <= Preferences.MAX_VALUE_LENGTH) next else kept
            })
            val seen = layout.finishedSeen.map { (key, at) -> "$key$NAME_SEPARATOR$at" }
            node.put(FINISHED_SEEN, seen.fold("") { kept, line ->
                val next = if (kept.isEmpty()) line else "$kept$SEPARATOR$line"
                if (next.length <= Preferences.MAX_VALUE_LENGTH) next else kept
            })
            val frame = layout.frame
            if (frame != null) {
                node.putInt(FRAME_X, frame.x)
                node.putInt(FRAME_Y, frame.y)
                node.putInt(FRAME_WIDTH, frame.width)
                node.putInt(FRAME_HEIGHT, frame.height)
                node.putBoolean(FRAME_MAXIMISED, frame.isMaximised)
            }
            node.flush()
        }
    }

    private fun Preferences.putOrRemove(key: String, value: Int?) {
        if (value == null) remove(key) else putInt(key, value)
    }

    companion object {
        const val NODE = "io/thernal/otto/desktop"
        private const val ABSENT = -1
        private const val FOLDED = "folded"
        private const val FOLDER_NAMES = "folderNames"
        private const val FINISHED_SEEN = "finishedSeen"
        private const val NAME_SEPARATOR = '\t'
        private const val SEPARATOR = "\n"
        private const val SIDEBAR = "sidebarWidth"
        private const val RAIL = "isRail"
        private const val CHAT = "chatWidth"
        private const val CHAT_COLLAPSED = "isChatCollapsed"
        private const val TIP_DISMISSED = "isTipDismissed"
        private const val FRAME_X = "frameX"
        private const val FRAME_Y = "frameY"
        private const val FRAME_WIDTH = "frameWidth"
        private const val FRAME_HEIGHT = "frameHeight"
        private const val FRAME_MAXIMISED = "frameMaximised"
    }
}
