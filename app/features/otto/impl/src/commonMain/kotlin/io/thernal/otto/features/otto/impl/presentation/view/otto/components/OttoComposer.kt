package io.thernal.otto.features.otto.impl.presentation.view.otto.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import otto.features.otto.impl.generated.resources.Res
import otto.features.otto.impl.generated.resources.otto_attach
import otto.features.otto.impl.generated.resources.otto_attach_close
import otto.features.otto.impl.generated.resources.otto_attach_files
import otto.features.otto.impl.generated.resources.otto_attach_files_caption
import otto.features.otto.impl.generated.resources.otto_attach_photos
import otto.features.otto.impl.generated.resources.otto_attach_photos_caption
import otto.features.otto.impl.generated.resources.otto_file_not_sent
import otto.features.otto.impl.generated.resources.otto_file_remove
import otto.features.otto.impl.generated.resources.otto_file_retry
import otto.features.otto.impl.generated.resources.otto_file_retry_label
import otto.features.otto.impl.generated.resources.otto_file_uploading
import otto.features.otto.impl.generated.resources.otto_photo_detail
import otto.features.otto.impl.generated.resources.otto_photo_remove
import otto.features.otto.impl.generated.resources.otto_placeholder
import otto.features.otto.impl.generated.resources.otto_reply_cancel
import otto.features.otto.impl.generated.resources.otto_send
import com.composables.icons.lucide.ArrowUp
import com.composables.icons.lucide.Image
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Paperclip
import com.composables.icons.lucide.RotateCw
import io.thernal.otto.core.designsystem.components.chip.DsChip
import io.thernal.otto.core.designsystem.components.composer.DsComposer
import io.thernal.otto.core.designsystem.components.composer.DsComposerAttach
import io.thernal.otto.core.designsystem.components.composer.DsComposerAttached
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.components.menu.DsMenuItem
import io.thernal.otto.core.designsystem.components.quote.DsQuote
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import io.thernal.otto.core.designsystem.overlay.api.domain.placement.OverlayPlacement
import io.thernal.otto.core.designsystem.overlay.api.presentation.dropdown.OverlayDropdown
import io.thernal.otto.features.otto.impl.domain.model.OttoPhoto
import io.thernal.otto.features.otto.impl.domain.model.OttoPickedFile
import io.thernal.otto.features.otto.impl.presentation.view.otto.contract.OTTO_PHOTOS
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoAttachmentItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoQuoteAuthor
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoQuoteItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoVoice
import io.thernal.otto.features.otto.impl.presentation.view.otto.photo.rememberOttoFilePicker
import io.thernal.otto.features.otto.impl.presentation.view.otto.photo.rememberOttoPhotoPicker
import org.jetbrains.compose.resources.stringResource

@Immutable
internal data class OttoComposerCallbacks(
    val onDraft: (String) -> Unit,
    val onSend: () -> Unit,
    val onCancelReply: () -> Unit,
    val onPhoto: (OttoPhoto) -> Unit,
    val onRemovePhoto: (Int) -> Unit,
    val onFile: (OttoPickedFile) -> Unit,
    val onRetryFile: (String) -> Unit,
    val onRemoveFile: (String) -> Unit,
    val onListen: () -> Unit = {},
    val onStopListening: () -> Unit = {},
)

/**
 * In a task's thread what is written goes to Otto about that task. While the draft answers a message, [reply] is its
 * chip above the field, and the field takes the cursor as the reply starts. The clip inside the field opens a menu of
 * photos and files; each one chosen is a card above the field, whose corner takes it off, and a message may be
 * attachments alone. One round key: the microphone while there is nothing to send ([voice]), send once there is.
 */
@Composable
internal fun OttoComposer(
    draft: State<String>,
    reply: State<OttoQuoteItem?>,
    photos: State<List<String>>,
    files: State<List<OttoAttachmentItem>>,
    callbacks: OttoComposerCallbacks,
    modifier: Modifier = Modifier,
    voice: State<OttoVoice> = rememberUpdatedState(OttoVoice.Unavailable),
) {
    val placeholder = stringResource(Res.string.otto_placeholder)

    val focus = remember { FocusRequester() }
    val quote = reply.value
    val names = photos.value
    val attached = files.value
    val pick = rememberOttoPhotoPicker(onPicked = callbacks.onPhoto)
    val pickFile = rememberOttoFilePicker(onPicked = callbacks.onFile)
    val isFull = names.size + attached.size >= OTTO_PHOTOS

    LaunchedEffect(quote) {
        if (quote != null) {
            focus.requestFocus()
        }
    }
    Column(
        modifier = modifier.padding(
            start = DsTheme.space.space12,
            top = DsTheme.space.space8,
            end = DsTheme.space.space12,
            bottom = DsTheme.space.space8,
        ),
        verticalArrangement = Arrangement.spacedBy(DsTheme.space.space8),
    ) {
        if (quote != null) {
            DsQuote(
                caption = quote.caption(isReplying = true),
                text = quote.text,
                onClose = callbacks.onCancelReply,
                closeLabel = stringResource(Res.string.otto_reply_cancel),
            )
        }
        if (names.isNotEmpty() || attached.isNotEmpty()) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space8),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                names.forEachIndexed { index, name ->
                    DsComposerAttached(
                        name = name,
                        detail = stringResource(Res.string.otto_photo_detail),
                        onRemove = { callbacks.onRemovePhoto(index) },
                        removeDescription = stringResource(Res.string.otto_photo_remove, name),
                        icon = Lucide.Image,
                    )
                }
                attached.forEach { item ->
                    OttoFileCard(
                        item = item,
                        onRetry = { callbacks.onRetryFile(item.id) },
                        onRemove = { callbacks.onRemoveFile(item.id) },
                    )
                }
            }
        }
        DsComposer(
            text = draft,
            onChange = callbacks.onDraft,
            onSend = callbacks.onSend,
            placeholder = placeholder,
            description = placeholder,
            sendIcon = Lucide.ArrowUp,
            sendDescription = stringResource(Res.string.otto_send),
            focusRequester = focus,
            hasAttachments = names.isNotEmpty() || attached.isNotEmpty(),
            attach = if (pick == null && pickFile == null) {
                null
            } else {
                { OttoAttachMenu(onPhotos = pick, onFiles = pickFile, isEnabled = !isFull) }
            },
            idle = when (val listening = voice.value) {
                OttoVoice.Unavailable -> null

                OttoVoice.Ready, OttoVoice.Listening -> {
                    {
                        OttoVoiceButton(
                            isListening = listening == OttoVoice.Listening,
                            onListen = callbacks.onListen,
                            onStop = callbacks.onStopListening,
                        )
                    }
                }
            },
        )
    }
}

/** The clip in the field and the menu it opens above it: Photos and Files, each where the phone can pick it. */
@Composable
private fun OttoAttachMenu(
    onPhotos: (() -> Unit)?,
    onFiles: (() -> Unit)?,
    isEnabled: Boolean,
) {
    var isOpen by remember { mutableStateOf(false) }

    OverlayDropdown(
        isExpanded = isOpen,
        onExpandedChange = { isExpanded -> isOpen = isExpanded },
        menuContent = {
            Column(modifier = Modifier.width(IntrinsicSize.Max).padding(vertical = DsTheme.space.space6)) {
                onPhotos?.let { open ->
                    DsMenuItem(
                        text = stringResource(Res.string.otto_attach_photos),
                        icon = Lucide.Image,
                        onClick = {
                            isOpen = false
                            open()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        caption = stringResource(Res.string.otto_attach_photos_caption),
                    )
                }
                onFiles?.let { open ->
                    DsMenuItem(
                        text = stringResource(Res.string.otto_attach_files),
                        icon = Lucide.Paperclip,
                        onClick = {
                            isOpen = false
                            open()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        caption = stringResource(Res.string.otto_attach_files_caption),
                    )
                }
            }
        },
        placement = OverlayPlacement.TopEnd,
        isWidthMatchingAnchor = false,
        isToggledByAnchor = false,
    ) {
        DsComposerAttach(
            isOpen = isOpen,
            onToggle = { isOpen = !isOpen },
            description = stringResource(Res.string.otto_attach),
            closeDescription = stringResource(Res.string.otto_attach_close),
            enabled = isEnabled,
        )
    }
}

/**
 * A file on the draft: a card with its name and size and no preview. While it uploads the card says how far it is;
 * one that did not go says so and has a Retry beside it. The card's corner takes the file off.
 */
@Composable
private fun OttoFileCard(
    item: OttoAttachmentItem,
    onRetry: () -> Unit,
    onRemove: () -> Unit,
) {
    DsComposerAttached(
        name = item.name,
        detail = when {
            item.isFailed -> stringResource(Res.string.otto_file_not_sent, item.size)
            item.percent != null -> stringResource(Res.string.otto_file_uploading, item.size, item.percent)
            else -> item.size
        },
        onRemove = onRemove,
        removeDescription = stringResource(Res.string.otto_file_remove, item.name),
        isFailed = item.isFailed,
    )
    if (item.isFailed) {
        val retry = stringResource(Res.string.otto_file_retry, item.name)
        DsChip(
            isSelected = false,
            onClick = onRetry,
            role = Role.Button,
            modifier = Modifier.semantics { contentDescription = retry },
        ) {
            DsIcon(icon = Lucide.RotateCw, contentDescription = null, size = DsTheme.size.iconSm)
            DsText(text = stringResource(Res.string.otto_file_retry_label), maxLines = 1)
        }
    }
}

@DsPreview
@Composable
private fun Preview() {
    OttoComposer(
        draft = rememberUpdatedState("Sabah üçün planı qur."),
        photos = rememberUpdatedState(listOf("IMG_2041.jpg")),
        files = rememberUpdatedState(
            listOf(
                OttoAttachmentItem(id = "f1", name = "build.apk", size = "48.2 MB", percent = 42, isFailed = false),
                OttoAttachmentItem(id = "f2", name = "log.zip", size = "1.1 GB", percent = null, isFailed = true),
            ),
        ),
        reply = rememberUpdatedState(
            OttoQuoteItem(
                messageId = "1",
                author = OttoQuoteAuthor.Otto,
                text = "The sign-out button does nothing on the profile screen",
            ),
        ),
        callbacks = OttoComposerCallbacks(
            onDraft = {},
            onSend = {},
            onCancelReply = {},
            onPhoto = {},
            onRemovePhoto = {},
            onFile = {},
            onRetryFile = {},
            onRemoveFile = {},
        ),
    )
}
