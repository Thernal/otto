package io.thernal.otto.features.home.impl.presentation.view.waiting

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import otto.features.home.impl.generated.resources.Res
import otto.features.home.impl.generated.resources.home_tab_waiting
import otto.features.home.impl.generated.resources.waiting_empty
import io.thernal.otto.core.designsystem.components.ot.OtAppBar
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.features.home.impl.presentation.components.QuietLine
import io.thernal.otto.features.home.impl.presentation.view.waiting.components.WaitingAskCard
import io.thernal.otto.features.home.impl.presentation.view.waiting.components.WaitingLookRow
import io.thernal.otto.features.home.impl.presentation.view.waiting.contract.WaitingCallbacks
import io.thernal.otto.features.home.impl.presentation.view.waiting.contract.WaitingIntent
import io.thernal.otto.features.home.impl.presentation.view.waiting.contract.WaitingState
import org.jetbrains.compose.resources.stringResource

/** The asks as cards, answered here; under them what waits for a look, each with its circle to say done. */
@Composable
internal fun WaitingContent(
    state: State<WaitingState>,
    onIntent: (WaitingIntent) -> Unit,
    callbacks: WaitingCallbacks,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize().background(OtTheme.colors.background02)) {
        OtAppBar(title = stringResource(Res.string.home_tab_waiting))
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(bottom = OtSpace.s12),
            verticalArrangement = Arrangement.spacedBy(OtSpace.s8),
        ) {
            val screen = state.value
            if (screen.isLoaded && screen.asks.isEmpty() && screen.looks.isEmpty()) {
                item(key = "empty") { QuietLine(text = stringResource(Res.string.waiting_empty)) }
            }
            items(items = screen.asks, key = { ask -> "a:" + ask.id }) { ask ->
                WaitingAskCard(
                    ask = ask,
                    isSending = ask.id in screen.sending,
                    onAnswer = { reply -> onIntent(WaitingIntent.Answer(askId = ask.id, reply = reply)) },
                    onOpen = { callbacks.onAgent(ask.macId, ask.sessionId) },
                )
            }
            items(items = screen.looks, key = { look -> "l:" + look.key }) { look ->
                WaitingLookRow(
                    look = look,
                    onDone = { onIntent(WaitingIntent.Done(key = look.key, finishedAt = look.finishedAt)) },
                    onOpen = { callbacks.onLook(look.macId, look.path, look.title, look.sessionId) },
                )
            }
        }
    }
}

@DsPreview
@Composable
private fun Preview() {
    WaitingContent(
        state = rememberUpdatedState(WaitingState(isLoaded = true)),
        onIntent = {},
        callbacks = WaitingCallbacks(onAgent = { _, _ -> }, onLook = { _, _, _, _ -> }),
    )
}
