package io.thernal.otto.features.otto.impl.presentation.view.otto.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.features.otto.impl.presentation.view.otto.contract.OttoCallbacks
import io.thernal.otto.features.otto.impl.presentation.view.otto.contract.OttoIntent
import io.thernal.otto.features.otto.impl.presentation.view.otto.mapper.label
import io.thernal.otto.features.otto.impl.presentation.view.otto.mapper.toOttoChatBarCallbacks
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoPhase
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoPlace
import io.thernal.otto.features.sessions.api.presentation.pane.TerminalPane
import io.thernal.otto.features.sessions.api.presentation.pane.TerminalPaneParams
import org.jetbrains.compose.resources.stringResource

/**
 * Otto's own window under the chat's head, as `otto chat` shows it at its computer; Otto's state in its place while no
 * session runs there. The messages, to speak or send a file, are a page behind the mic.
 */
@Composable
internal fun OttoWindow(
    place: OttoPlace,
    bar: State<OttoChatBarState>,
    onIntent: (OttoIntent) -> Unit,
    callbacks: OttoCallbacks,
    modifier: Modifier = Modifier,
) {
    val barCallbacks = onIntent.toOttoChatBarCallbacks(callbacks = callbacks)
    Column(modifier = modifier.fillMaxSize().background(OtTheme.colors.background01)) {
        OttoChatBar(
            state = bar,
            callbacks = barCallbacks.copy(menu = barCallbacks.menu.copy(onSearch = callbacks.onSearch)),
        )
        if (place !is OttoPlace.Terminal) {
            return@Column
        }
        val sessionId = place.sessionId
        if (sessionId != null) {
            TerminalPane(
                params = TerminalPaneParams(macId = place.macId, sessionId = sessionId, onSpeak = callbacks.onChat),
                modifier = Modifier.weight(1f).fillMaxWidth(),
            )
        } else {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                DsText(
                    text = stringResource(bar.value.phase.label()),
                    modifier = Modifier.padding(OtSpace.s24),
                    style = OtTheme.type.small,
                    color = OtTheme.colors.content04,
                )
            }
        }
    }
}

@DsPreview
@Composable
private fun Preview() {
    OttoWindow(
        place = OttoPlace.Terminal(macId = "m", sessionId = null),
        bar = rememberUpdatedState(OttoChatBarState(phase = OttoPhase.Starting, mac = null, hasBack = false)),
        onIntent = {},
        callbacks = OttoCallbacks(onBack = {}, onPairAgain = {}),
    )
}
