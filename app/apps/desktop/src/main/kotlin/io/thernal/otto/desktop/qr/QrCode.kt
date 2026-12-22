package io.thernal.otto.desktop.qr

import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

/** A QR code as a square of modules, [isDark] for each; the quiet zone is the drawing's to keep. */
class QrCode(val size: Int, private val modules: BooleanArray) {
    fun isDark(x: Int, y: Int): Boolean = modules[y * size + x]

    companion object {
        /** The code for [text], with medium error correction. */
        fun of(text: String): QrCode {
            val matrix = QRCodeWriter().encode(
                text,
                BarcodeFormat.QR_CODE,
                0,
                0,
                mapOf(EncodeHintType.MARGIN to 0, EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M),
            )
            val size = matrix.width
            return QrCode(size, BooleanArray(size * size) { index -> matrix[index % size, index / size] })
        }
    }
}
