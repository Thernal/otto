package io.thernal.otto.features.otto.impl.presentation.view.otto.components

import otto.features.otto.impl.generated.resources.Res
import otto.features.otto.impl.generated.resources.otto_listen
import otto.features.otto.impl.generated.resources.otto_stop_listening
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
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
 * The composer's key while the draft is empty: the microphone, which fills the draft with what the phone
 * hears. The microphone is asked for on the first tap, and listening starts once allowed; refused for good, the tap
 * opens the app's settings. Listening, it is a stop key.
 */
@Composable
internal fun OttoVoiceButton(
    isListening: Boolean,
    onListen: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val microphone = rememberPermissionState(AppPermission.Microphone)
    val status = microphone.status
    var isAsking by remember { mutableStateOf(false) }

    LaunchedEffect(status.isGranted) {
        if (status.isGranted && isAsking) {
            isAsking = false
            onListen()
        }
    }

    DsComposerKey(
        icon = if (isListening) {
            Lucide.Square
        } else {
            Lucide.Mic
        },
        label = if (isListening) {
            stringResource(Res.string.otto_stop_listening)
        } else {
            stringResource(Res.string.otto_listen)
        },
        onClick = {
            when {
                isListening -> onStop()

                status.isGranted -> onListen()

                status.canRequest -> {
                    isAsking = true
                    microphone.request()
                }

                else -> microphone.openSettings()
            }
        },
        modifier = modifier,
        isFilled = isListening,
    )
}

@DsPreview
@Composable
private fun Preview() {
    Row(horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space8)) {
        OttoVoiceButton(isListening = false, onListen = {}, onStop = {})
        OttoVoiceButton(isListening = true, onListen = {}, onStop = {})
    }
}
