package io.thernal.otto.core.designsystem.components.clipboard

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalClipboard
import kotlinx.coroutines.launch

/** Puts the text it is given on the clipboard as plain text. */
@Composable
fun rememberDsCopyText(): (String) -> Unit {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()

    return { text -> scope.launch { clipboard.setClipEntry(plainTextClipEntry(text)) } }
}
