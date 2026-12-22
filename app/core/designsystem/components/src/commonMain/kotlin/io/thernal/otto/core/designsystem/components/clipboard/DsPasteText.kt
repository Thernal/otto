package io.thernal.otto.core.designsystem.components.clipboard

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import kotlinx.coroutines.launch

/** Gives the clipboard's text to [onText], when there is one. */
@Composable
fun rememberDsPasteText(onText: (String) -> Unit): () -> Unit {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()

    return {
        scope.launch {
            val text = clipboard.getClipEntry()?.plainText()
            if (!text.isNullOrEmpty()) {
                onText(text)
            }
        }
    }
}

/** The entry's text; `null` for a picture or a file. */
internal expect fun ClipEntry.plainText(): String?
