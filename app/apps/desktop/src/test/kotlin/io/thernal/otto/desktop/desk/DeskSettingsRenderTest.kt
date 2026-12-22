package io.thernal.otto.desktop.desk

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import io.thernal.otto.core.daemon.PairEvent
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import io.thernal.otto.core.designsystem.foundation.theme.DsThemeProvider
import io.thernal.otto.desktop.Outcome
import io.thernal.otto.desktop.settings.DeskSettings
import io.thernal.otto.desktop.settings.ThemeChoice
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import org.jetbrains.skia.EncodedImageFormat

/** Renders Settings and the first open offscreen; writes PNGs to `OTTO_SHOTS` when it is set, and is skipped without it. */
class DeskSettingsRenderTest {
    private val folder = System.getenv("OTTO_SHOTS")?.takeIf { it.isNotBlank() }?.let(::File)

    private val devices = listOf(
        DeskDevice("m1", DeskDeviceKind.Computer, "Quiet Heron", "Linux · box", "online", true, "This computer · Otto runs here", canRename = true),
        DeskDevice("m2", DeskDeviceKind.Computer, "Amber Fox", "macOS · studio", "3 h ago", false, canRemove = true),
        DeskDevice("d1", DeskDeviceKind.Phone, "Kitchen phone", "Android · Pixel 9", "online", true, canRename = true, canRemove = true),
    )

    @Test
    fun `Settings in light and dark with a custom colour`() {
        val out = folder ?: return
        out.mkdirs()
        for (isDark in listOf(false, true)) {
            val settings = DeskSettings(theme = if (isDark) ThemeChoice.Dark else ThemeChoice.Light, accentHue = 200)
            shoot(out, "settings-${if (isDark) "dark" else "light"}", isDark, settings.accentHue, 1100) {
                DeskSettingsPage(desk = DeskState(devices = devices, settings = settings, appVersion = "1.0.0"))
            }
        }
    }

    @Test
    fun `the first open, both steps`() {
        val out = folder ?: return
        out.mkdirs()
        shoot(out, "welcome-name", false, 96, 700) {
            DeskWelcome(
                defaultName = "Quiet Heron",
                onRename = { Outcome.Done },
                pair = { flowOf() },
                onNamed = {},
                onDone = {},
                isDark = false,
                accentHue = 96,
            )
        }
        shoot(out, "pair-panel", false, 96, 700) {
            DeskPairPanel(pair = { flowOf(PairEvent.Open("c0de", "otto://pair?code=c0de&kid=k1d", 0)) })
        }
    }

    @OptIn(ExperimentalComposeUiApi::class)
    private fun shoot(out: File, name: String, isDark: Boolean, hue: Int, height: Int, content: @Composable () -> Unit) {
        val scene = ImageComposeScene(width = 900 * SCALE, height = height * SCALE, density = Density(SCALE.toFloat()), coroutineContext = Dispatchers.Unconfined) {
            DsThemeProvider(isDark = isDark, accentHue = hue, textFont = DeskFont, isFlat = true) {
                Box(Modifier.fillMaxSize().background(DsTheme.colors.background01)) { content() }
            }
        }
        try {
            var nanos = 0L
            repeat(FRAMES) {
                scene.render(nanos)
                nanos += FRAME_NANOS
                Thread.sleep(SETTLE_MS)
            }
            val png = scene.render(nanos).encodeToData(EncodedImageFormat.PNG)?.bytes
            assertTrue(png != null && png.isNotEmpty())
            File(out, "$name.png").writeBytes(png!!)
        } finally {
            scene.close()
        }
    }

    private companion object {
        const val SCALE = 2
        const val FRAMES = 12
        const val FRAME_NANOS = 100_000_000L
        const val SETTLE_MS = 50L
    }
}
