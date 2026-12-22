package io.thernal.otto.desktop.desk

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.unit.Density
import io.thernal.otto.core.designsystem.components.state.DsState
import io.thernal.otto.core.protocol.AgentRepoDto
import io.thernal.otto.core.protocol.LiveState
import io.thernal.otto.desktop.layout.DeskLayout
import io.thernal.otto.desktop.layout.MemoryLayoutStore
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.jetbrains.skia.EncodedImageFormat

/**
 * The folders of the column and Otto's draft in the real window: what a folder's agents do together, folding and
 * opening them all, a folder's own name, and the words typed for Otto outliving a visit to another page. PNGs of each
 * step go to `OTTO_SHOTS` when it is set.
 */
@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class DeskFoldersTest {
    private val folder = System.getenv("OTTO_SHOTS")?.takeIf { it.isNotBlank() }?.let(::File)

    /** The fixtures' two repos on this computer, and one where an agent works while another stopped. */
    private val board = DeskAgentsFixtures.board.let { board ->
        val registry = board.live.getValue("m1").getValue("d")
        val docs = AgentRepoDto(hub = "Otto", name = "Otto docs", path = "/Users/me/Otto docs")
        val working = registry.copy(name = "Docs pass", project = "Otto docs", cwd = docs.path, repo = docs, state = LiveState.Working)
        val stopped = working.copy(name = "Spec read", state = LiveState.Idle)
        board.copy(live = board.live + ("m1" to board.live.getValue("m1") + mapOf("f" to working, "g" to stopped)))
    }
    private val desk = DeskFixtures.state(board).copy(macId = "m1").toDesk(DeskFixtures.now, DeskFixtures.timeZone)

    @Test
    fun `a folder is what its agents do together, a wait over work over the stopped, offline as such`() {
        val states = desk.agents.folders.associate { it.repoName to it.state }

        assertEquals(DsState.Needs, states["Otto app"])
        assertEquals(DsState.Working, states["Otto docs"])
        assertEquals(DsState.Idle, states["Otto mac"])
        assertEquals(DsState.Offline, states["Atlas"])
    }

    @Test
    fun `a folder this desktop named shows that name in its place, an empty name gives back the computer's`() {
        val layout = DeskLayout(MemoryLayoutStore())
        layout.renameFolder(MAC, "Daemon")

        val named = desk.agents.named(layout.folderNames).folders
        assertEquals(desk.agents.folders.map { it.key }, named.map { it.key }, "a name moves no folder")
        assertEquals("Otto mac", named.single { it.name == "Daemon" }.repoName)

        layout.renameFolder(MAC, null)
        assertEquals(desk.agents.folders, desk.agents.named(layout.folderNames).folders)
    }

    @Test
    fun `the head folds the shown computer's folders while one is open and opens them all when none is`() {
        val layout = DeskLayout(MemoryLayoutStore())
        val navigator = DeskNavigator(desk.agents, DeskPage.Chat, DeskActions(), layout, DeskUi())
        layout.toggleFold(APP)

        navigator.toggleAllFolders()
        assertEquals(setOf(APP, DOCS, MAC), layout.folded)

        navigator.toggleAllFolders()
        assertEquals(emptySet(), layout.folded)
    }

    @Test
    fun `the words typed for Otto are there again after another page, and the folders fold, open and take a name`() {
        val ui = DeskUi()
        val layout = DeskLayout(MemoryLayoutStore())
        var page: DeskPage by mutableStateOf(DeskPage.Chat)
        val actions = DeskActions(onPage = { page = it })
        val messages = DeskFixtures.chat.toMessages(desk.waiting, DeskFixtures.timeZone)
        val scene = ImageComposeScene(width = WIDTH * SCALE, height = HEIGHT * SCALE, density = Density(SCALE.toFloat()), coroutineContext = Dispatchers.Unconfined) {
            val shown = desk.copy(agents = desk.agents.named(layout.folderNames))
            val entries = deskEntries(DeskContext(shown, page, actions, layout, ui, CoroutineScope(Dispatchers.Unconfined), DeskHost()))
            DeskWindow(
                desk = shown,
                page = page,
                messages = messages,
                problem = null,
                actions = actions,
                layout = layout,
                ui = ui,
                entries = entries,
            )
        }
        var nanos = 0L
        fun frames() = repeat(FRAMES) {
            nanos += FRAME_NANOS
            scene.render(nanos)
            Thread.sleep(SETTLE_MS)
        }
        fun shoot(name: String) {
            frames()
            val out = folder ?: return
            out.mkdirs()
            val png = scene.render(nanos).encodeToData(EncodedImageFormat.PNG)?.bytes
            assertTrue(png != null && png.isNotEmpty())
            File(out, "$name.png").writeBytes(png!!)
        }
        fun type(text: String) {
            text.forEach { char ->
                // A key typed, as the system sends it after the key went down.
                val typed = java.awt.event.KeyEvent(
                    java.awt.Canvas(), java.awt.event.KeyEvent.KEY_TYPED, 0L, 0, java.awt.event.KeyEvent.VK_UNDEFINED, char,
                )
                scene.sendKeyEvent(KeyEvent(key = Key.Unknown, type = KeyEventType.Unknown, codePoint = char.code, nativeEvent = typed))
            }
            frames()
        }
        try {
            shoot("folders-1-states")

            // A click in Otto's composer, at the foot of the chat, gives it the keys.
            val composer = Offset(x = COMPOSER_X * SCALE, y = COMPOSER_Y * SCALE)
            scene.sendPointerEvent(PointerEventType.Press, composer, buttons = PointerButtons(isPrimaryPressed = true), button = PointerButton.Primary)
            scene.sendPointerEvent(PointerEventType.Release, composer, button = PointerButton.Primary)
            frames()
            type(TYPED)
            assertEquals(TYPED, ui.ottoDraft.value)
            shoot("draft-1-typed-for-otto")

            page = DeskPage.Agent(DeskAgentRef("m1", "a"))
            shoot("draft-2-an-agent-page")

            page = DeskPage.Chat
            shoot("draft-3-back-on-otto")
            assertEquals(TYPED, ui.ottoDraft.value)

            DeskNavigator(desk.agents, page, actions, layout, ui).toggleAllFolders()
            shoot("folders-2-all-collapsed")
            assertEquals(setOf(APP, DOCS, MAC), layout.folded)

            DeskNavigator(desk.agents, page, actions, layout, ui).toggleAllFolders()
            shoot("folders-3-all-expanded")
            assertEquals(emptySet(), layout.folded)

            ui.renaming = MAC
            shoot("folders-4-rename-dialog")

            layout.renameFolder(MAC, "Daemon")
            ui.renaming = null
            shoot("folders-5-renamed")
        } finally {
            scene.close()
        }
    }

    private companion object {
        const val APP = "repo:m1|/Users/me/Otto app"
        const val DOCS = "repo:m1|/Users/me/Otto docs"
        const val MAC = "repo:m1|/Users/me/Otto mac"
        const val TYPED = "Half a thought for Otto"
        const val COMPOSER_X = 700f
        const val COMPOSER_Y = 763f
        const val WIDTH = 1280
        const val HEIGHT = 800
        const val SCALE = 2
        const val FRAMES = 6
        const val FRAME_NANOS = 100_000_000L
        const val SETTLE_MS = 30L
    }
}
