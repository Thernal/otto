package io.thernal.otto.desktop.desk

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.thernal.otto.core.daemon.PairEvent
import io.thernal.otto.core.designsystem.components.button.DsButton
import io.thernal.otto.core.designsystem.components.button.DsButtonSize
import io.thernal.otto.core.designsystem.components.button.size.small
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import io.thernal.otto.desktop.qr.DeskQr
import kotlinx.coroutines.flow.Flow

/**
 * A pairing of this computer for a phone: the QR to scan from Settings → Devices → Add a device on the phone, and how
 * it ended. A pairing that expired or failed is opened again with the button.
 */
@Composable
internal fun DeskPairPanel(
    pair: () -> Flow<PairEvent>,
    modifier: Modifier = Modifier,
) {
    var attempt by remember { mutableIntStateOf(0) }
    var event by remember(attempt) { mutableStateOf<PairEvent?>(null) }
    var url by remember(attempt) { mutableStateOf<String?>(null) }
    var problem by remember(attempt) { mutableStateOf<String?>(null) }
    LaunchedEffect(attempt) {
        runCatching {
            pair().collect { next ->
                if (next is PairEvent.Open) {
                    url = next.url
                }
                event = next
            }
        }.onFailure { problem = it.message ?: "The daemon could not be reached" }
    }
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(DsTheme.space.space12),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val code = url
        when (val current = event) {
            is PairEvent.Paired -> DsText(text = "Paired — the phone is in Devices now", style = DsTheme.typography.body)
            is PairEvent.Rejected -> Retry("The pairing was turned down: ${current.reason}") { attempt++ }
            PairEvent.Expired -> Retry("The code expired") { attempt++ }
            else -> when {
                problem != null -> Retry(problem.orEmpty()) { attempt++ }
                code != null -> {
                    DeskQr(text = code, size = 224.dp)
                    DsText(
                        text = "On the phone: Settings → Devices → Add a device, then scan this",
                        style = DsTheme.typography.body,
                        color = DsTheme.colors.content02,
                    )
                }
                else -> DsText(text = "Opening a pairing…", style = DsTheme.typography.body, color = DsTheme.colors.content02)
            }
        }
    }
}

@Composable
private fun Retry(text: String, onRetry: () -> Unit) {
    DsText(text = text, style = DsTheme.typography.body, color = DsTheme.colors.content02)
    DsButton(onClick = onRetry, size = DsButtonSize.small) { DsText(text = "New code") }
}
