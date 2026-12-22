package io.thernal.otto.core.designsystem.components.clipboard

import android.content.ClipData
import androidx.compose.ui.platform.ClipEntry

internal actual fun plainTextClipEntry(text: String): ClipEntry {
    return ClipEntry(ClipData.newPlainText(null, text))
}
