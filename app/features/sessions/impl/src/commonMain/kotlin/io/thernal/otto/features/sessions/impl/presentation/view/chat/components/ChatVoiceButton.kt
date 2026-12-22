package io.thernal.otto.features.sessions.impl.presentation.view.chat.components

import otto.features.sessions.impl.generated.resources.Res
import otto.features.sessions.impl.generated.resources.chat_listen
import otto.features.sessions.impl.generated.resources.chat_record
import otto.features.sessions.impl.generated.resources.chat_stop_listening
import otto.features.sessions.impl.generated.resources.chat_stop_recording
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.composables.icons.lucide.AudioLines
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Mic
import com.composables.icons.lucide.Square
import io.thernal.otto.core.designsystem.components.composer.DsComposerKey
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import io.thernal.otto.core.permissions.api.domain.AppPermission
import io.thernal.otto.core.permissions.api.domain.canRequest
import io.thernal.otto.core.permissions.api.domain.isGranted
import io.thernal.otto.core.permissions.api.presentation.rememberPermissionState
import org.jetbrains.compose.resources.stringResource

/**
 * Starts and stops what the microphone hears for the draft — the phone's recognizer, or a recording for the Mac.
 * The microphone is asked for on the first tap, and it starts once allowed; refused for good, the tap opens the
 * app's settings. Active, it is a stop key.
 */
@Composable
internal fun ChatVoiceButton(
    icon: ImageVector,
    label: String,
    stopLabel: String,
    isActive: Boolean,
    onStart: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val microphone = rememberPermissionState(AppPermission.Microphone)
    val status = microphone.status
    var isAsking by remember { mutableStateOf(false) }

    LaunchedEffect(status.isGranted) {
        if (status.isGranted && isAsking) {
            isAsking = false
            onStart()
        }
    }

    DsComposerKey(
        icon = if (isActive) {
            Lucide.Square
        } else {
            icon
        },
        label = if (isActive) {
            stopLabel
        } else {
            label
        },
        onClick = {
            when {
                isActive -> onStop()

                status.isGranted -> onStart()

                status.canRequest -> {
                    isAsking = true
                    microphone.request()
                }

                else -> microphone.openSettings()
            }
        },
        modifier = modifier,
        isFilled = isActive,
        isEnabled = enabled,
    )
}

@DsPreview
@Composable
private fun Preview() {
    val listen = stringResource(Res.string.chat_listen)
    val stopListening = stringResource(Res.string.chat_stop_listening)
    val record = stringResource(Res.string.chat_record)
    val stopRecording = stringResource(Res.string.chat_stop_recording)
    Row(horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space8)) {
        ChatVoiceButton(
            icon = Lucide.Mic,
            label = listen,
            stopLabel = stopListening,
            isActive = false,
            onStart = {},
            onStop = {},
        )
        ChatVoiceButton(
            icon = Lucide.Mic,
            label = listen,
            stopLabel = stopListening,
            isActive = true,
            onStart = {},
            onStop = {},
        )
        ChatVoiceButton(
            icon = Lucide.AudioLines,
            label = record,
            stopLabel = stopRecording,
            isActive = false,
            onStart = {},
            onStop = {},
        )
    }
}
