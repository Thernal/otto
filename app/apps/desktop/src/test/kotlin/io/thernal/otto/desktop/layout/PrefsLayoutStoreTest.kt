package io.thernal.otto.desktop.layout

import java.util.prefs.Preferences
import kotlin.test.Test
import kotlin.test.assertEquals

class PrefsLayoutStoreTest {
    @Test
    fun `the layout round-trips through preferences`() {
        val node = Preferences.userRoot().node("io/thernal/otto/desktop-test/${System.nanoTime()}")
        try {
            val store = PrefsLayoutStore(node)
            assertEquals(StoredLayout(), store.load())
            val layout = StoredLayout(
                sidebarWidth = 250,
                isRail = true,
                chatWidth = 480,
                isChatCollapsed = true,
                frame = WindowFrame(10, 20, 1280, 828, isMaximised = true),
                folded = setOf("repo:m1|/a"),
                folderNames = mapOf("repo:m1|/a" to "Daemon", "repo:m2|/b c" to "Otto · app"),
            )
            store.save(layout)
            assertEquals(layout, PrefsLayoutStore(node).load())
            store.save(layout.copy(sidebarWidth = null))
            assertEquals(null, store.load().sidebarWidth)
        } finally {
            node.removeNode()
        }
    }
}
