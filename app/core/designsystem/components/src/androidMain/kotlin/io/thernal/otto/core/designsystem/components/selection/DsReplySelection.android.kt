package io.thernal.otto.core.designsystem.components.selection

import androidx.compose.foundation.text.contextmenu.builder.item
import androidx.compose.foundation.text.contextmenu.data.TextContextMenuItem
import androidx.compose.foundation.text.contextmenu.data.TextContextMenuKeys
import androidx.compose.foundation.text.contextmenu.data.TextContextMenuSession
import androidx.compose.foundation.text.contextmenu.modifier.appendTextContextMenuComponents
import androidx.compose.foundation.text.contextmenu.modifier.filterTextContextMenuComponents
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.LocalClipboard
import android.content.ClipboardManager

/**
 * Compose gives no way to read the words a selection holds, only to copy them. So the menu's Reply runs the Copy
 * item's own action, and the clipboard this container provides — which puts a copy on the real one every other time —
 * hands the words it was given to [onReply] instead, once, after Reply armed it.
 */
@Composable
actual fun DsReplySelection(
    replyLabel: String,
    onReply: (String) -> Unit,
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    val clipboard = LocalClipboard.current
    val reply = rememberUpdatedState(onReply)
    val capture = remember(clipboard) { ReplyClipboard(clipboard = clipboard, onReply = { text -> reply.value(text) }) }

    CompositionLocalProvider(LocalClipboard provides capture) {
        SelectionContainer(
            modifier = modifier
                .filterTextContextMenuComponents { component ->
                    if (component.key == TextContextMenuKeys.CopyKey && component is TextContextMenuItem) {
                        capture.copy = component.onClick
                    }
                    true
                }
                .appendTextContextMenuComponents {
                    item(key = REPLY_KEY, label = replyLabel) {
                        capture.isArmed = true
                        capture.copy?.invoke(this)
                    }
                },
            content = content,
        )
    }
}

@Suppress("DEPRECATION", "OVERRIDE_DEPRECATION") // The interface still asks for the native clipboard.
private class ReplyClipboard(
    private val clipboard: Clipboard,
    private val onReply: (String) -> Unit,
) : Clipboard {
    var copy: ((TextContextMenuSession) -> Unit)? = null
    var isArmed: Boolean = false

    override val nativeClipboard: ClipboardManager
        get() = clipboard.nativeClipboard

    override suspend fun getClipEntry(): ClipEntry? {
        return clipboard.getClipEntry()
    }

    override suspend fun setClipEntry(clipEntry: ClipEntry?) {
        if (!isArmed) {
            clipboard.setClipEntry(clipEntry)
            return
        }
        isArmed = false
        clipEntry?.clipData?.takeIf { data -> data.itemCount > 0 }?.getItemAt(0)?.text?.toString()
            ?.takeIf { words -> words.isNotBlank() }
            ?.let(onReply)
    }
}

private const val REPLY_KEY = "reply"
