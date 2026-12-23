package io.thernal.otto.features.otto.impl.presentation.view.otto.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import com.composables.icons.lucide.Terminal
import io.thernal.otto.core.designsystem.components.button.size.small
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.features.otto.impl.presentation.view.otto.components.OttoChatBar
import io.thernal.otto.features.otto.impl.presentation.view.otto.components.OttoChatBarCallbacks
import io.thernal.otto.features.otto.impl.presentation.view.otto.components.OttoChatBarState
import io.thernal.otto.features.otto.impl.presentation.view.otto.components.OttoMenuCallbacks
import io.thernal.otto.features.otto.impl.presentation.view.otto.components.OttoWindow
import io.thernal.otto.features.otto.impl.presentation.view.otto.mapper.label
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoPhase
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoPlace
import io.thernal.otto.features.sessions.api.presentation.pane.TerminalPane
import io.thernal.otto.features.sessions.api.presentation.pane.TerminalPaneParams
import org.jetbrains.compose.resources.stringResource
import otto.features.otto.impl.generated.resources.Res
import otto.features.otto.impl.generated.resources.otto_no_window

/**
 * Otto's own window under the page's head, as `otto chat` shows it at its computer; where it has none, or no session
 * runs in it, a line that says so.
 */
@Composable
internal fun OttoWindow(
    place: OttoPlace,
    bar: State<OttoChatBarState>,
    callbacks: OttoChatBarCallbacks,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize().background(OtTheme.colors.background01)) {
        OttoChatBar(state = bar, callbacks = callbacks)
        when (place) {
            OttoPlace.Unknown -> Unit

            OttoPlace.Nowhere -> OttoWindowLine(
                text = stringResource(
                    if (bar.value.phase in GONE_PHASES) {
                        bar.value.phase.label()
                    } else {
                        Res.string.otto_no_window
                    },
                ),
                modifier = Modifier.weight(1f),
            )

            is OttoPlace.Terminal -> {
                val sessionId = place.sessionId
                if (sessionId != null) {
                    TerminalPane(
                        params = TerminalPaneParams(macId = place.macId, sessionId = sessionId),
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                    )
                } else {
                    OttoWindowLine(text = stringResource(bar.value.phase.label()), modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun OttoWindowLine(
    text: String,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        BasicText(
            text = text,
            modifier = Modifier.padding(OtSpace.s24),
            style = OtTheme.type.small.copy(color = OtTheme.colors.content04, textAlign = TextAlign.Center),
        )
    }
}

/** Otto runs nowhere: its state is all there is to say. */
private val GONE_PHASES = setOf(OttoPhase.Offline, OttoPhase.Stopped)

@DsPreview
@Composable
private fun Preview() {
    OttoWindow(
        place = OttoPlace.Terminal(macId = "m", sessionId = null),
        bar = rememberUpdatedState(OttoChatBarState(phase = OttoPhase.Starting, mac = null, hasBack = false)),
        callbacks = OttoChatBarCallbacks(
            onBack = {},
            onRenew = {},
            menu = OttoMenuCallbacks(onFiles = {}, onStop = {}),
        ),
    )
}
