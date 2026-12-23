package io.thernal.otto.core.designsystem.components.ot

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import io.thernal.otto.core.designsystem.foundation.ot.OtDevice
import io.thernal.otto.core.designsystem.foundation.ot.OtThemeProvider
import kotlin.test.Test
import kotlin.test.assertEquals
import org.jetbrains.skia.Bitmap

class OtMenuItemTest {
    @Test
    fun `what stands at the end stands there with and without a word beside the label`() {
        assertEquals(lastDrawn(meta = null), lastDrawn(meta = "server"))
        assertEquals(lastDrawn(meta = null), lastDrawn(meta = "a word too long for the room there is in this row"))
    }

    /** The last column of the row anything is drawn in. */
    private fun lastDrawn(meta: String?): Int {
        val scene = ImageComposeScene(width = WIDTH, height = HEIGHT, density = Density(1f)) {
            OtThemeProvider(isDark = true, device = OtDevice.Desk) {
                OtMenuItem(label = "Atlas", onClick = {}, meta = meta, end = "2h")
            }
        }
        try {
            val bitmap = Bitmap.makeFromImage(scene.render())
            return (0 until WIDTH).last { x -> (0 until HEIGHT).any { y -> bitmap.getColor(x, y) ushr ALPHA > 0 } }
        } finally {
            scene.close()
        }
    }

    private companion object {
        const val WIDTH = 320
        const val HEIGHT = 40
        const val ALPHA = 24
    }
}
