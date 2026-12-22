@file:OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)

package io.thernal.otto.desktop.desk

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.unit.Density
import io.thernal.otto.core.daemon.CommandResult
import io.thernal.otto.core.designsystem.foundation.theme.DsThemeProvider
import io.thernal.otto.desktop.agent.ArchiveModel
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.jetbrains.skia.EncodedImageFormat

/** The archive's page in a real scene: the first chat opens beside the rows. */
class DeskArchivePaneTest {
    private val opened = mutableListOf<String?>()
    private val scope = CoroutineScope(Dispatchers.Unconfined)
    private val model = ArchiveModel(
        command = { _, args ->
            opened += args["sessionId"]
            CommandResult.Done(
                """{"messages":[{"id":"u1","role":"user","text":"Every push should carry a route.","at":1},""" +
                    """{"id":"a1","role":"assistant","text":"Done. The old deep link keeps working.","at":2}],"before":"u1"}""",
            )
        },
    )
    private val closed = listOf(
        DeskClosed(
            macId = "m1",
            sessionId = "s1",
            name = "Push routes",
            repo = "Otto · mac",
            branch = "feat/push-route",
            model = "Sonnet 5.5",
            closedAt = System.currentTimeMillis(),
            took = 3_120_000,
            state = "done",
            result = "Every push carries a route to the agent's chat; the old deep link keeps working.",
            checked = "cargo test — 22 pass",
        ),
        DeskClosed(
            macId = "m1",
            sessionId = "s2",
            name = "Notification spike",
            repo = "Otto · app",
            branch = "spike/notify",
            model = "Haiku",
            closedAt = System.currentTimeMillis() - 3 * 86_400_000L,
            state = "failed",
            result = "Failed: the deep link needed a daemon change first, so you closed it.",
        ),
    )
    private val actions = DeskActions(
        archive = DeskArchiveActions(onQuery = model::query, onOpen = { scope.launch { model.open(it) } }),
    )

    @Test
    fun `a wide page opens the first closed chat by itself`() {
        open(isDark = false) {}
        assertEquals(listOf<String?>("s1"), opened)
        assertEquals("s1", model.state.value.selected?.sessionId)
    }

    /** Pictures of the archive, into `OTTO_SHOTS`. */
    @Test
    fun `the archive, light and dark`() {
        val out = System.getenv("OTTO_SHOTS")?.takeIf { it.isNotBlank() }?.let(::File) ?: return
        out.mkdirs()
        for (isDark in listOf(false, true)) {
            open(isDark) { scene ->
                val image = scene.render(2_000_000_000L).encodeToData(EncodedImageFormat.PNG)!!
                File(out, "desktop-archive-${if (isDark) "dark" else "light"}.png").writeBytes(image.bytes)
            }
        }
    }

    private fun open(isDark: Boolean, use: (ImageComposeScene) -> Unit) {
        model.update(closed, listOf(DeskComputer(id = "m1", name = "Studio", isOnline = true)))
        val scene = ImageComposeScene(width = 1900, height = 1400, density = Density(2f), coroutineContext = Dispatchers.Unconfined) {
            DsThemeProvider(isDark = isDark, textFont = DeskFont, isFlat = true) {
                val archive by model.state.collectAsState()
                DeskArchivePane(archive, actions)
            }
        }
        try {
            repeat(5) { scene.render((it + 1) * 100_000_000L) }
            use(scene)
        } finally {
            scene.close()
        }
    }
}
