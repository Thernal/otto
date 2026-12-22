package io.thernal.otto.features.sessions.impl.presentation.view.chat.components

import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.ImmutableList
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatAttachedItem
import io.thernal.otto.features.otto.api.presentation.picker.LocalOttoPickers
import io.thernal.otto.features.otto.api.domain.model.OttoSharedPhoto
import io.thernal.otto.features.otto.api.domain.model.OttoSharedFile
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import otto.features.sessions.impl.generated.resources.Res
import otto.features.sessions.impl.generated.resources.chat_answer
import otto.features.sessions.impl.generated.resources.chat_drop_recording
import otto.features.sessions.impl.generated.resources.chat_listen
import otto.features.sessions.impl.generated.resources.chat_listening
import otto.features.sessions.impl.generated.resources.chat_message
import otto.features.sessions.impl.generated.resources.chat_outside_tmux
import otto.features.sessions.impl.generated.resources.chat_outside_tmux_description
import otto.features.sessions.impl.generated.resources.chat_record
import otto.features.sessions.impl.generated.resources.chat_recording
import otto.features.sessions.impl.generated.resources.chat_reply
import otto.features.sessions.impl.generated.resources.chat_send
import otto.features.sessions.impl.generated.resources.chat_stop_listening
import otto.features.sessions.impl.generated.resources.chat_stop_recording
import otto.features.sessions.impl.generated.resources.chat_terminal
import otto.features.sessions.impl.generated.resources.chat_transcribing
import com.composables.icons.lucide.ArrowUp
import com.composables.icons.lucide.AudioLines
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Mic
import com.composables.icons.lucide.X
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis
import io.thernal.otto.core.designsystem.components.button.DsButtonSize
import io.thernal.otto.core.designsystem.components.button.DsIconButton
import io.thernal.otto.core.designsystem.components.button.emphasis.quiet
import io.thernal.otto.core.designsystem.components.button.size.small
import io.thernal.otto.core.designsystem.components.composer.DsComposer
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import org.jetbrains.compose.resources.stringResource

/**
 * [canType]: the session runs in tmux on its computer, where the daemon types for the phone, or it waits for a reply
 * or an answer, which [target] says the text is; [isOutsideTmux]: it takes no typing because it runs outside tmux,
 * which the field says. [name]: the agent's. [canListen]: the draft can be spoken here;
 * [canRecord]: recorded for the computer to write down, which takes the composer until the text is back — one of the
 * two, as Settings → Sound → Input chose. [canAttach]: photos and files can go with the words, a message typed into
 * the pane; [isFull] once four are on it.
 */
internal data class ChatComposerState(
    val target: ChatComposerTarget,
    val name: String,
    val canType: Boolean,
    val isOutsideTmux: Boolean = false,
    val canListen: Boolean,
    val isListening: Boolean,
    val canRecord: Boolean,
    val isRecording: Boolean,
    val isTranscribing: Boolean,
    val isSending: Boolean,
    val canAttach: Boolean = false,
    val isFull: Boolean = false,
)

internal enum class ChatComposerTarget {
    Session,
    Reply,
    Answer,
    Terminal,
}

@Immutable
internal data class ChatComposerCallbacks(
    val onDraft: (String) -> Unit,
    val onSend: () -> Unit,
    val onListen: () -> Unit,
    val onStopListening: () -> Unit,
    val onRecord: () -> Unit,
    val onFinishRecording: () -> Unit,
    val onDropRecording: () -> Unit,
    val onPhoto: (OttoSharedPhoto) -> Unit,
    val onFile: (OttoSharedFile) -> Unit,
    val onRetryFile: (String) -> Unit,
    val onRemoveFile: (String) -> Unit,
)

/**
 * The agent's composer (round 14's third): the photos and files on the message above the field, the field with the
 * clip at its inner end (Photos, Files), and one round key beside it — the voice key while there is nothing to send
 * (the phone's dictation, or a recording for the computer to write down, as Settings → Sound → Input chose), the send
 * key once there is. While it records, a key inside the field drops the recording instead. The turn is stopped from
 * the head's menu.
 */
@Composable
internal fun ChatComposer(
    state: State<ChatComposerState>,
    draft: State<String>,
    callbacks: ChatComposerCallbacks,
    modifier: Modifier = Modifier,
    attached: State<ImmutableList<ChatAttachedItem>> = rememberUpdatedState(persistentListOf()),
) {
    val composer = state.value
    val space = DsTheme.space
    val items = attached.value
    val pickers = LocalOttoPickers.current
    val pickPhoto = pickers.rememberPhotoPicker(onPicked = callbacks.onPhoto)
    val pickFile = pickers.rememberFilePicker(onPicked = callbacks.onFile)
    val canPick = composer.canAttach && (pickPhoto != null || pickFile != null)
    val placeholder = stringResource(
        when {
            composer.isOutsideTmux -> Res.string.chat_outside_tmux
            composer.isRecording -> Res.string.chat_recording
            composer.isTranscribing -> Res.string.chat_transcribing
            composer.isListening -> Res.string.chat_listening
            composer.target == ChatComposerTarget.Answer -> Res.string.chat_answer
            composer.target == ChatComposerTarget.Terminal -> Res.string.chat_terminal
            composer.target == ChatComposerTarget.Reply -> Res.string.chat_reply
            else -> Res.string.chat_message
        },
        composer.name,
    )
    val description = if (composer.isOutsideTmux) {
        stringResource(Res.string.chat_outside_tmux_description)
    } else {
        placeholder
    }

    Column(
        modifier = modifier.padding(
            start = space.space12,
            top = space.space8,
            end = space.space12,
            bottom = space.space12,
        ),
        verticalArrangement = Arrangement.spacedBy(space.space8),
    ) {
        if (items.isNotEmpty()) {
            ChatAttachedRow(items = items, onRetry = callbacks.onRetryFile, onRemove = callbacks.onRemoveFile)
        }
        ChatComposerField(
            composer = composer,
            draft = draft,
            callbacks = callbacks,
            placeholder = placeholder,
            description = description,
            hasAttachments = items.isNotEmpty(),
            attachMenu = if (canPick) {
                { ChatAttachMenu(onPhotos = pickPhoto, onFiles = pickFile, isEnabled = !composer.isFull) }
            } else {
                null
            },
        )
    }
}

/** The field and its keys; [description] what a screen reader says of it; [attachMenu] the clip, photos and files. */
@Composable
private fun ChatComposerField(
    composer: ChatComposerState,
    draft: State<String>,
    callbacks: ChatComposerCallbacks,
    placeholder: String,
    description: String,
    hasAttachments: Boolean,
    attachMenu: (@Composable () -> Unit)?,
) {
    val isRecordingBusy = composer.isRecording || composer.isTranscribing
    DsComposer(
        text = draft,
        onChange = callbacks.onDraft,
        onSend = callbacks.onSend,
        placeholder = placeholder,
        description = description,
        sendIcon = Lucide.ArrowUp,
        sendDescription = stringResource(Res.string.chat_send),
        maxLines = COMPOSER_LINES,
        isSending = composer.isSending,
        hasAttachments = hasAttachments,
        attach = if (composer.isRecording) {
            {
                DsIconButton(
                    icon = Lucide.X,
                    contentDescription = stringResource(Res.string.chat_drop_recording),
                    onClick = callbacks.onDropRecording,
                    emphasis = DsButtonEmphasis.quiet,
                    size = DsButtonSize.small,
                )
            }
        } else {
            attachMenu
        },
        idle = when {
            composer.canRecord && !composer.isListening -> {
                {
                    ChatVoiceButton(
                        icon = Lucide.AudioLines,
                        label = stringResource(Res.string.chat_record),
                        stopLabel = stringResource(Res.string.chat_stop_recording),
                        isActive = composer.isRecording,
                        onStart = callbacks.onRecord,
                        onStop = callbacks.onFinishRecording,
                        enabled = !composer.isSending && !composer.isTranscribing,
                    )
                }
            }

            composer.canListen && !composer.isTranscribing -> {
                {
                    ChatVoiceButton(
                        icon = Lucide.Mic,
                        label = stringResource(Res.string.chat_listen),
                        stopLabel = stringResource(Res.string.chat_stop_listening),
                        isActive = composer.isListening,
                        onStart = callbacks.onListen,
                        onStop = callbacks.onStopListening,
                        enabled = !composer.isSending,
                    )
                }
            }

            else -> null
        },
        enabled = composer.canType && !isRecordingBusy,
    )
}

/** A message of a few sentences shows whole; a longer one scrolls inside the field. */
private const val COMPOSER_LINES = 6

@DsPreview
@Composable
private fun Preview() {
    ChatComposer(
        state = rememberUpdatedState(
            ChatComposerState(
                target = ChatComposerTarget.Session,
                name = "Notification taps",
                canType = true,
                canListen = true,
                isListening = false,
                canRecord = true,
                isRecording = false,
                isTranscribing = false,
                isSending = false,
            ),
        ),
        draft = rememberUpdatedState("Push it, then tag v0.1.1."),
        callbacks = ChatComposerCallbacks(
            onDraft = {},
            onSend = {},
            onListen = {},
            onStopListening = {},
            onRecord = {},
            onFinishRecording = {},
            onDropRecording = {},
            onPhoto = {},
            onFile = {},
            onRetryFile = {},
            onRemoveFile = {},
        ),
    )
}
