package io.thernal.otto.core.designsystem.components.markdown

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalClipboard
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis
import io.thernal.otto.core.designsystem.components.button.DsButtonSize
import io.thernal.otto.core.designsystem.components.button.DsIconButton
import io.thernal.otto.core.designsystem.components.button.emphasis.quiet
import io.thernal.otto.core.designsystem.components.button.size.small
import io.thernal.otto.core.designsystem.components.clipboard.plainTextClipEntry
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Puts the whole of [code] on the clipboard and shows it is done for [DsTheme.motion]'s `confirm`. */
@Composable
internal fun CodeCopyKey(
    code: String,
    copy: DsCodeCopy,
) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    var isCopied by remember(code) { mutableStateOf(false) }

    LaunchedEffect(isCopied) {
        if (isCopied) {
            delay(DsTheme.motion.confirm.toLong())
            isCopied = false
        }
    }
    DsIconButton(
        icon = if (isCopied) {
            copy.doneIcon
        } else {
            copy.icon
        },
        contentDescription = copy.label,
        onClick = {
            scope.launch { clipboard.setClipEntry(plainTextClipEntry(code)) }
            isCopied = true
        },
        emphasis = DsButtonEmphasis.quiet,
        size = DsButtonSize.small,
    )
}
