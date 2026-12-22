package io.thernal.otto.desktop.desk

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.unit.Density
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Search
import io.thernal.otto.core.designsystem.foundation.theme.DsThemeProvider
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.Dispatchers

/** The ⌘K palette: its filter, and ↑ ↓ ↩ and Esc through a scene. */
@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class DeskPaletteTest {
    private val ran = mutableListOf<String>()

    private fun entry(id: String, label: String, group: DeskGroup = DeskGroup.Do, isEnabled: Boolean = true) = DeskEntry(
        id = id,
        label = label,
        icon = Lucide.Search,
        group = group,
        menu = null,
        run = { ran += id },
        isEnabled = isEnabled,
        reason = "Off".takeIf { !isEnabled },
    )

    private val entries = listOf(
        entry("help", "Help us", DeskGroup.Help),
        entry(PALETTE_ID, "Keyboard shortcuts and actions", DeskGroup.Help),
        entry("home", "Home", DeskGroup.GoTo),
        entry("tasks", "Tasks", DeskGroup.GoTo),
        entry("off", "Stop Otto's turn", isEnabled = false),
        entry("find", "Find in chat"),
    )

    @Test
    fun `the filter matches the label in any case, groups in order, and leaves the palette's own entry out`() {
        assertEquals(listOf("home", "tasks", "off", "find", "help"), entries.matching("").map { it.id })
        assertEquals(listOf("tasks", "off"), entries.matching("TAS").map { it.id } + entries.matching("stop").map { it.id }.filter { it == "off" })
        assertEquals(listOf("find"), entries.matching(" find ").map { it.id })
        assertEquals(emptyList(), entries.matching("zzz"))
    }

    private fun scene(isOpen: androidx.compose.runtime.MutableState<Boolean>): ImageComposeScene {
        return ImageComposeScene(width = 800, height = 600, density = Density(1f), coroutineContext = Dispatchers.Unconfined) {
            DsThemeProvider(isDark = false) {
                if (isOpen.value) {
                    DeskPalette(entries = entries, onClose = { isOpen.value = false })
                }
            }
        }
    }

    private fun ImageComposeScene.press(key: Key) {
        sendKeyEvent(KeyEvent(key = key, type = KeyEventType.KeyDown))
        render()
    }

    @Test
    fun `down moves and enter runs the row and closes`() {
        val isOpen = mutableStateOf(true)
        val scene = scene(isOpen)
        try {
            scene.render()
            scene.render()
            scene.press(Key.DirectionDown)
            scene.press(Key.Enter)
            assertEquals(listOf("tasks"), ran)
            assertEquals(false, isOpen.value)
        } finally {
            scene.close()
        }
    }

    @Test
    fun `up stays at the first row and enter on a row that is off does nothing`() {
        val isOpen = mutableStateOf(true)
        val scene = scene(isOpen)
        try {
            scene.render()
            scene.render()
            scene.press(Key.DirectionUp)
            scene.press(Key.DirectionDown)
            scene.press(Key.DirectionDown)
            scene.press(Key.Enter)
            assertEquals(emptyList(), ran)
            assertEquals(true, isOpen.value)
            scene.press(Key.DirectionUp)
            scene.press(Key.Enter)
            assertEquals(listOf("tasks"), ran)
        } finally {
            scene.close()
        }
    }

    @Test
    fun `escape closes`() {
        val isOpen = mutableStateOf(true)
        val scene = scene(isOpen)
        try {
            scene.render()
            scene.render()
            scene.press(Key.Escape)
            assertEquals(false, isOpen.value)
            assertEquals(emptyList(), ran)
        } finally {
            scene.close()
        }
    }
}
