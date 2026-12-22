package io.thernal.otto.desktop.qr

import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import kotlin.test.Test
import kotlin.test.assertEquals

class QrCodeTest {
    /** The code drawn black on white with its quiet zone, read back the way a camera would. */
    private fun decode(code: QrCode): String {
        val quiet = 4
        val side = (code.size + 2 * quiet) * 4
        val pixels = IntArray(side * side) { index ->
            val x = index % side / 4 - quiet
            val y = index / side / 4 - quiet
            if (x in 0 until code.size && y in 0 until code.size && code.isDark(x, y)) BLACK else WHITE
        }
        return QRCodeReader().decode(BinaryBitmap(HybridBinarizer(RGBLuminanceSource(side, side, pixels)))).text
    }

    @Test
    fun `the pairing address decodes to itself`() {
        val url = "otto://pair?code=Zm9vYmFyYmF6cXV4&kid=3q2-7wAB1c9d"
        assertEquals(url, decode(QrCode.of(url)))
    }

    @Test
    fun `an address without keys decodes too`() {
        val url = "otto://pair?code=Zm9vYmFyYmF6cXV4"
        assertEquals(url, decode(QrCode.of(url)))
    }

    private companion object {
        const val BLACK = 0xFF000000.toInt()
        const val WHITE = 0xFFFFFFFF.toInt()
    }
}
