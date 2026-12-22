package io.thernal.otto.desktop.desk

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import io.thernal.otto.core.daemon.PairEvent
import io.thernal.otto.core.designsystem.components.button.DsButton
import io.thernal.otto.core.designsystem.components.field.DsTextField
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import io.thernal.otto.core.designsystem.foundation.theme.DsThemeProvider
import io.thernal.otto.core.protocol.DeviceNames
import io.thernal.otto.desktop.Outcome
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

/**
 * The first open, shown once: "Name this computer" with the daemon's name prefilled (Enter keeps it), then "Pair a
 * phone" with the QR. [onNamed] runs when the name step is over, so the first open is remembered even when the window
 * is closed on the pairing; [onDone] ends it.
 */
@Composable
internal fun DeskWelcome(
    defaultName: String,
    onRename: suspend (String) -> Outcome,
    pair: () -> Flow<PairEvent>,
    onNamed: () -> Unit,
    onDone: () -> Unit,
    isDark: Boolean,
    accentHue: Int,
    modifier: Modifier = Modifier,
) {
    DsThemeProvider(isDark = isDark, accentHue = accentHue, textFont = DeskFont, isFlat = true) {
        var isPairing by remember { mutableStateOf(false) }
        Box(
            modifier = modifier.fillMaxSize().background(DsTheme.colors.background01),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier.widthIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(DsTheme.space.space16),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (isPairing) {
                    DsText(text = "Pair a phone", style = DsTheme.typography.title)
                    DeskPairPanel(pair = pair)
                    DsButton(onClick = onDone) { DsText(text = "Done") }
                } else {
                    NameStep(defaultName = defaultName, onRename = onRename, onNext = {
                        onNamed()
                        isPairing = true
                    })
                }
            }
        }
    }
}

@Composable
private fun NameStep(defaultName: String, onRename: suspend (String) -> Outcome, onNext: () -> Unit) {
    var text by remember { mutableStateOf(defaultName) }
    var problem by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val isValid = DeviceNames.valid(text) != null
    val next = {
        scope.launch {
            // Keeping the daemon's name asks nothing of it: the name stays a default one.
            val outcome = if (text.trim() == defaultName) Outcome.Done else onRename(text)
            when (outcome) {
                Outcome.Done -> onNext()
                is Outcome.Failed -> problem = outcome.reason
            }
        }
        Unit
    }
    DsText(text = "Name this computer", style = DsTheme.typography.title)
    DsText(
        text = "Your phones and other computers show it in their lists. You can change it later in Settings.",
        style = DsTheme.typography.body,
        color = DsTheme.colors.content02,
    )
    DsTextField(
        text = rememberUpdatedState(text),
        onChange = {
            text = it
            problem = null
        },
        label = "Name",
        error = problem ?: if (isValid) null else "A name is 1 to ${DeviceNames.MAX_LENGTH} characters",
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { if (isValid) next() }),
    )
    DsButton(onClick = { next() }, enabled = isValid) { DsText(text = "Continue") }
}
