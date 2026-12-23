package io.thernal.otto.desktop.desk

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.thernal.otto.core.daemon.PairEvent
import io.thernal.otto.core.designsystem.components.button.DsButton
import io.thernal.otto.core.designsystem.components.ot.OtButton
import io.thernal.otto.core.designsystem.components.ot.OtEmphasis
import io.thernal.otto.core.designsystem.components.ot.OtField
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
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
    modifier: Modifier = Modifier,
) {
    var isPairing by remember { mutableStateOf(false) }
    Box(
        modifier = modifier.fillMaxSize().background(OtTheme.colors.background01),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 420.dp),
            verticalArrangement = Arrangement.spacedBy(OtSpace.s16),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (isPairing) {
                BasicText("Pair a phone", style = OtTheme.type.lead.copy(color = OtTheme.colors.content01, textAlign = TextAlign.Center))
                DeskPairPanel(pair = pair)
                DsButton(onClick = onDone) { BasicText("Done") }
            } else {
                NameStep(defaultName = defaultName, onRename = onRename, onNext = {
                    onNamed()
                    isPairing = true
                })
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
    DsText(text = "Name this computer", style = OtTheme.type.lead.copy(color = OtTheme.colors.content01, textAlign = TextAlign.Center))
    BasicText("Your phones and other computers show it in their lists. You can change it later in Settings.", style = OtTheme.type.body.copy(color = OtTheme.colors.content03, textAlign = TextAlign.Center))
    OtField(
        value = text,
        onValue = {
            text = it
            problem = null
        },
        placeholder = "Name",
        onEnter = { if (isValid) next() },
        modifier = Modifier.fillMaxWidth(),
    )
    (problem ?: if (isValid) null else "A name is 1 to ${DeviceNames.MAX_LENGTH} characters")?.let { said ->
        BasicText(said, style = OtTheme.type.small.copy(color = OtTheme.colors.content03))
    }
    OtButton("Continue", onClick = { next() }, enabled = isValid, emphasis = OtEmphasis.Primary)
}
