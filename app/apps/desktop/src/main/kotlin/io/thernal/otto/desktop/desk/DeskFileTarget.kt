package io.thernal.otto.desktop.desk

import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.awtTransferable
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type

/**
 * A chat that takes files: dropped on it, or pasted with ⌘V (Ctrl+V) while a file or a picture is on the clipboard —
 * text pastes as ever. They join [files]; [ui] shows the drop hint while files are dragged over it.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun Modifier.deskFileTarget(files: SnapshotStateList<DeskOutgoing>, ui: DeskUi): Modifier {
    val target = remember(files, ui) {
        object : DragAndDropTarget {
            override fun onEntered(event: DragAndDropEvent) {
                ui.isDropping = true
            }

            override fun onExited(event: DragAndDropEvent) {
                ui.isDropping = false
            }

            override fun onEnded(event: DragAndDropEvent) {
                ui.isDropping = false
            }

            override fun onDrop(event: DragAndDropEvent): Boolean {
                ui.isDropping = false
                val dropped = event.awtTransferable.outgoing()
                files += dropped
                return dropped.isNotEmpty()
            }
        }
    }
    return dragAndDropTarget(shouldStartDragAndDrop = { it.awtTransferable.hasFiles() }, target = target)
        .onPreviewKeyEvent { event ->
            val isPaste = event.type == KeyEventType.KeyDown && event.isCommandPressed() && event.key == Key.V
            val pasted = if (isPaste) clipboardOutgoing() else emptyList()
            files += pasted
            pasted.isNotEmpty()
        }
}
