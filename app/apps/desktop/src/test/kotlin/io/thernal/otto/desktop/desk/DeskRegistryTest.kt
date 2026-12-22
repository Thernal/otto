package io.thernal.otto.desktop.desk

import io.thernal.otto.core.daemon.HostOs
import io.thernal.otto.core.designsystem.components.state.DsState
import io.thernal.otto.desktop.layout.DeskLayout
import io.thernal.otto.desktop.layout.MemoryLayoutStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

/** The registry's rules: what is on, what is off and why, and that no shortcut is bound twice. */
class DeskRegistryTest {
    private fun entries(
        desk: DeskState = DeskState(),
        page: DeskPage = DeskPage.Chat,
        layout: DeskLayout = DeskLayout(MemoryLayoutStore()),
        ui: DeskUi = DeskUi(),
        actions: DeskActions = DeskActions(),
    ) = deskEntries(DeskContext(desk, page, actions, layout, ui, CoroutineScope(Dispatchers.Unconfined), DeskHost())).associateBy { it.id }

    private fun otto(state: DsState, canStop: Boolean) = DeskOtto(state, description = "", canStop = canStop, line = "", age = "")

    @Test
    fun `no shortcut is bound twice and every id is its own`() {
        val all = deskEntries(DeskContext(DeskState(), DeskPage.Chat, DeskActions(), DeskLayout(MemoryLayoutStore()), DeskUi(), CoroutineScope(Dispatchers.Unconfined), DeskHost()))
        val chords = all.mapNotNull { it.chord }
        assertEquals(chords.size, chords.toSet().size, "a shortcut is bound twice")
        assertEquals(all.size, all.map { it.id }.toSet().size)
        // Settings and Quit are the system menu's: the menu bar registers no accelerator for them.
        assertTrue(all.filter { it.isSystemKey }.map { it.id }.toSet() == setOf("go-settings", "quit"))
    }

    @Test
    fun `the shortcuts read as the tooltips and the sidebar write them`() {
        val all = entries()
        assertEquals("⌘,", all.getValue("go-settings").chord?.label(HostOs.MacOs))
        assertEquals("⌘N", all.getValue("new-agent").chord?.label(HostOs.MacOs))
        assertNull(all.getValue("renew").chord)
        assertEquals("⌘.", all.getValue("stop").chord?.label(HostOs.MacOs))
        assertEquals("⌘K", all.getValue(PALETTE_ID).chord?.label(HostOs.MacOs))
        assertEquals("⌘0", all.getValue("reset-layout").chord?.label(HostOs.MacOs))
    }

    @Test
    fun `stop follows the stop key's rule and reason`() {
        val working = DeskState(otto = otto(DsState.Working, canStop = true))
        assertTrue(entries(working).getValue("stop").isEnabled)
        assertNull(entries(working).getValue("stop").reason)
        val idle = DeskState(otto = otto(DsState.Idle, canStop = false))
        assertFalse(entries(idle).getValue("stop").isEnabled)
        assertEquals("Nothing to stop — Otto is idle", entries(idle).getValue("stop").reason)
        val waiting = DeskState(otto = otto(DsState.Needs, canStop = false))
        assertEquals("Nothing to stop — Otto is waiting for you", entries(waiting).getValue("stop").reason)
        val offline = DeskState(otto = otto(DsState.Offline, canStop = false))
        assertEquals("Can't stop — the computer is offline", entries(offline).getValue("stop").reason)
        val stopping = working.copy(isStopping = true)
        assertFalse(entries(stopping).getValue("stop").isEnabled)
    }

    @Test
    fun `Otto's chat is a Go entry that shows it, and a search or the composer brings the chat page`() {
        val ui = DeskUi()
        val shown = ui.chatRequests
        entries(ui = ui).getValue("go-chat").run()
        assertTrue(ui.chatRequests > shown)
        val before = ui.chatRequests
        entries(ui = ui).getValue("go-chat").run()
        assertTrue(ui.chatRequests > before && ui.isComposerFocusWanted)
    }

    @Test
    fun `every entry of the menu bar sits in a menu and Quit is the system's`() {
        val all = entries()
        assertNull(all.getValue("quit").menu)
        assertEquals(DeskMenu.Help, all.getValue(PALETTE_ID).menu)
        assertEquals(DeskMenu.Go, all.getValue("go-settings").menu)
    }
}
