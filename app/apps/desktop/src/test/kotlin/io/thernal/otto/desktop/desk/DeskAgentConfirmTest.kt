@file:OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)

package io.thernal.otto.desktop.desk

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.unit.Density
import io.thernal.otto.core.designsystem.foundation.theme.DsThemeProvider
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.Dispatchers
import org.jetbrains.skia.EncodedImageFormat

class DeskAgentConfirmTest {
    private val agent = DeskPointFixtures.base.copy(branch = "feat/x", childCount = 2, descendantCount = 3)

    @Test
    fun `clearing says the branch stays and the agents keep running`() {
        assertEquals(
            listOf("It starts fresh on feat/x: the folder, the branch and its files stay.", "Its 2 agents keep running."),
            agent.confirmLines(isClose = false, gitStatus = null),
        )
    }

    @Test
    fun `closing says what stays, and the folder's state once it is read`() {
        assertEquals(
            listOf(
                "The chat goes to the archive.",
                "Its worktree stays until feat/x is merged, with its commits and uncommitted files.",
                "Now: 2 changed",
            ),
            agent.copy(isWorktree = true).confirmLines(isClose = true, gitStatus = "2 changed"),
        )
        assertEquals(
            listOf("The chat goes to the archive.", "Its folder stays as it is."),
            agent.copy(branch = "").confirmLines(isClose = true, gitStatus = null),
        )
    }

    @Test
    fun `the column counts the agents one started, and all under it`() {
        val parent = DeskAgentsFixtures.desk.agents.agent(DeskAgentRef("m1", "b"))!!
        assertEquals(1 to 1, parent.childCount to parent.descendantCount)
    }

    @Test
    fun `the dialog opens on its confirm key, so enter confirms with the agents kept`() {
        var confirmed: Boolean? = null
        val scene = ImageComposeScene(width = 1600, height = 1400, density = Density(2f), coroutineContext = Dispatchers.Unconfined) {
            DsThemeProvider(isDark = false, textFont = DeskFont, isFlat = true) {
                DeskAgentConfirmDialog(
                    agent = agent,
                    isClose = true,
                    gitStatus = { "feat/x · 2 changed" },
                    onConfirm = { confirmed = it },
                    onDismiss = {},
                )
            }
        }
        try {
            var nanos = 0L
            val frames = {
                repeat(5) {
                    nanos += 100_000_000L
                    scene.render(nanos)
                }
            }
            frames()
            System.getenv("OTTO_SHOTS")?.takeIf { it.isNotBlank() }?.let(::File)?.let { out ->
                out.mkdirs()
                val image = scene.render(2_000_000_000L).encodeToData(EncodedImageFormat.PNG)!!
                File(out, "desktop-close-light.png").writeBytes(image.bytes)
            }
            scene.sendKeyEvent(KeyEvent(key = Key.Enter, type = KeyEventType.KeyDown, codePoint = '\n'.code))
            scene.sendKeyEvent(KeyEvent(key = Key.Enter, type = KeyEventType.KeyUp))
            frames()
        } finally {
            scene.close()
        }
        assertEquals(false, confirmed)
    }
}
