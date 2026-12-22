package io.thernal.otto.desktop.desk

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.DropdownMenu
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.Key
import com.composables.icons.lucide.ArrowUp
import com.composables.icons.lucide.Image
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Paperclip
import io.thernal.otto.core.designsystem.components.composer.DsComposer
import io.thernal.otto.core.designsystem.components.composer.DsComposerAttach
import io.thernal.otto.core.designsystem.components.density.DsDensity
import io.thernal.otto.core.designsystem.components.menu.DsMenuItem
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * A desk chat's message entry (round 14's third composer): the files put on the message above the field, each with its
 * ×; the field with the clip at its inner end, which opens Photos and Files; one round key outside it, send. The
 * desktop has no dictation, so the key is send alone, quiet while there is nothing to send. Files dropped on the chat
 * or pasted join [files] too ([deskFileTarget]).
 */
@Composable
internal fun DeskComposer(
    draft: MutableState<String>,
    files: SnapshotStateList<DeskOutgoing>,
    placeholder: String,
    onSend: () -> Unit,
    isSending: Boolean,
    focusRequester: FocusRequester,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(DsTheme.space.space12)) {
        if (files.isNotEmpty()) {
            DeskOutgoingRow(files = files, onRemove = { files.remove(it) })
        }
        DsComposer(
            text = draft,
            onChange = { draft.value = it },
            onSend = onSend,
            placeholder = placeholder,
            description = placeholder,
            sendIcon = Lucide.ArrowUp,
            sendDescription = "Send  ${enterName()}",
            density = DsDensity.Desk,
            isSending = isSending,
            focusRequester = focusRequester,
            hasAttachments = files.isNotEmpty(),
            attach = { DeskAttachKey(onPicked = { files += it }) },
        )
    }
}

/** The clip inside the field and its menu: Photos (pictures only) and Files (any). */
@Composable
private fun DeskAttachKey(onPicked: (List<DeskOutgoing>) -> Unit) {
    var isOpen by remember { mutableStateOf(false) }
    val pick = { isPhotos: Boolean ->
        isOpen = false
        onPicked(pickFiles(isPhotos = isPhotos))
    }
    Box {
        DeskTip(text = "Attach a photo or a file — or drop it here, or paste with ${DeskChord(Key.V).label()}") {
            DsComposerAttach(
                isOpen = isOpen,
                onToggle = { isOpen = !isOpen },
                description = "Attach",
                closeDescription = "Close",
            )
        }
        DropdownMenu(expanded = isOpen, onDismissRequest = { isOpen = false }) {
            DsMenuItem(
                text = "Photos",
                icon = Lucide.Image,
                onClick = { pick(true) },
                modifier = Modifier.fillMaxWidth(),
                caption = "A screenshot or a picture",
            )
            DsMenuItem(
                text = "Files",
                icon = Lucide.Paperclip,
                onClick = { pick(false) },
                modifier = Modifier.fillMaxWidth(),
                caption = "A log, a PDF, any file",
            )
        }
    }
}
