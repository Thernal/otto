package io.thernal.otto.core.designsystem.components.clipboard

import androidx.compose.ui.platform.ClipEntry

internal actual fun ClipEntry.plainText(): String? {
    return (0 until clipData.itemCount).firstNotNullOfOrNull { index -> clipData.getItemAt(index).text }?.toString()
}
