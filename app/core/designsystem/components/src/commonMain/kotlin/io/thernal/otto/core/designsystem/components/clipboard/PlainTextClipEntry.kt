package io.thernal.otto.core.designsystem.components.clipboard

import androidx.compose.ui.platform.ClipEntry

/** [text] as the platform's clipboard holds plain text, for [androidx.compose.ui.platform.Clipboard.setClipEntry]. */
internal expect fun plainTextClipEntry(text: String): ClipEntry
