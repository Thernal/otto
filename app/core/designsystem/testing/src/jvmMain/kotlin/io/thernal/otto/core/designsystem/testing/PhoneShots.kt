package io.thernal.otto.core.designsystem.testing

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.graphics.asComposeCanvas
import androidx.compose.ui.platform.FrameRecomposer
import androidx.compose.ui.platform.PlatformContext
import androidx.compose.ui.platform.PlatformInsets
import androidx.compose.ui.platform.PlatformWindowInsets
import androidx.compose.ui.scene.CanvasLayersComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import io.thernal.otto.core.designsystem.foundation.ot.OtDevice
import io.thernal.otto.core.designsystem.foundation.ot.OtThemeProvider
import io.thernal.otto.core.designsystem.overlay.api.presentation.host.OverlayHost
import io.thernal.otto.core.designsystem.overlay.impl.presentation.host.overlayRenderers
import java.io.File
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import org.jetbrains.skia.Color
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface

/**
 * A phone's screens drawn offscreen with its system bars over them, as PNGs in `OTTO_PHONE_SHOTS`; without that
 * variable nothing is drawn. The status bar is washed green and the gesture bar red, so what sits under them shows.
 */
class PhoneShots(private val dispatcher: CoroutineDispatcher = Dispatchers.Unconfined) {
    private val folder = System.getenv("OTTO_PHONE_SHOTS")?.takeIf(String::isNotBlank)?.let(::File)

    /** [keyboard]: how high the open keyboard stands, in dp; 0 while it is closed. */
    fun shoot(
        name: String,
        keyboard: Int = 0,
        themes: List<Boolean> = listOf(true, false),
        content: @Composable () -> Unit,
    ) {
        val out = folder ?: return
        out.mkdirs()
        themes.forEach { isDark ->
            val theme = if (isDark) {
                "dark"
            } else {
                "light"
            }
            File(out, "$name-$theme.png").writeBytes(draw(isDark = isDark, keyboard = keyboard, content = content))
        }
    }

    @OptIn(InternalComposeUiApi::class)
    private fun draw(
        isDark: Boolean,
        keyboard: Int,
        content: @Composable () -> Unit,
    ): ByteArray {
        val surface = Surface.makeRasterN32Premul(width = WIDTH * SCALE, height = HEIGHT * SCALE)
        val recomposer = FrameRecomposer(dispatcher) {}
        val scene = CanvasLayersComposeScene(
            frameRecomposer = recomposer,
            density = Density(SCALE.toFloat()),
            size = IntSize(width = WIDTH * SCALE, height = HEIGHT * SCALE),
            platformContext = PhoneContext(keyboard = keyboard),
        )
        try {
            scene.setContent(recomposer.compositionContext) {
                OtThemeProvider(isDark = isDark, device = OtDevice.Phone) {
                    // The app's own sheets and dialogs, so that an open one is in the picture.
                    CompositionLocalProvider(values = overlayRenderers().toTypedArray()) {
                        OverlayHost(content = content)
                    }
                }
            }
            val canvas = surface.canvas.asComposeCanvas()
            repeat(FRAMES) { frame ->
                surface.canvas.clear(Color.BLACK)
                recomposer.performFrame(frame * FRAME_NANOS)
                scene.measureAndLayout()
                scene.draw(canvas)
                Thread.sleep(SETTLE_MS)
            }
            surface.canvas.drawBars(keyboard = keyboard)
            return checkNotNull(surface.makeImageSnapshot().encodeToData(EncodedImageFormat.PNG)).bytes
        } finally {
            scene.close()
            recomposer.close()
        }
    }

    private fun org.jetbrains.skia.Canvas.drawBars(keyboard: Int) {
        val height = (HEIGHT * SCALE).toFloat()
        wash(top = 0f, bottom = (STATUS * SCALE).toFloat(), wash = STATUS_WASH)
        wash(top = height - GESTURES * SCALE, bottom = height, wash = GESTURE_WASH)
        if (keyboard > 0) {
            wash(top = height - keyboard * SCALE, bottom = height, wash = KEYBOARD_WASH)
        }
    }

    private fun org.jetbrains.skia.Canvas.wash(
        top: Float,
        bottom: Float,
        wash: Int,
    ) {
        val width = (WIDTH * SCALE).toFloat()
        drawRect(
            r = Rect(left = 0f, top = top, right = width, bottom = bottom),
            paint = Paint().apply { color = wash },
        )
    }
}

@OptIn(InternalComposeUiApi::class)
private class PhoneContext(keyboard: Int) : PlatformContext by PlatformContext.Empty() {
    override val windowInsets: PlatformWindowInsets = object : PlatformWindowInsets {
        override val statusBars = Edges(top = STATUS * SCALE)
        override val navigationBars = Edges(bottom = GESTURES * SCALE)
        override val systemBars = Edges(top = STATUS * SCALE, bottom = GESTURES * SCALE)
        override val ime = Edges(bottom = keyboard * SCALE)
    }
}

@OptIn(InternalComposeUiApi::class)
private class Edges(
    override val top: Int = 0,
    override val bottom: Int = 0,
) : PlatformInsets {
    override val left = 0
    override val right = 0
}

// A Pixel 10a's screen, its status bar and the gesture bar, in dp.
private const val WIDTH = 412
private const val HEIGHT = 924
private const val STATUS = 48
private const val GESTURES = 24
private const val SCALE = 2

private const val FRAMES = 12
private const val FRAME_NANOS = 100_000_000L
private const val SETTLE_MS = 40L

private const val STATUS_WASH = 0x5500FF00
private const val GESTURE_WASH = 0x66FF0000
private const val KEYBOARD_WASH = 0xAA808080.toInt()
