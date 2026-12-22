package io.thernal.otto.core.designsystem.components.tooltip

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.TooltipState
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * A tooltip over [content], above it: one sentence, "what it does" and, on the desktop, its shortcut after two spaces.
 * A mouse resting on [content] for half a second shows it until the mouse leaves or presses; a touch's press-and-hold
 * shows it for a moment and it goes by itself. A disabled control inside still shows it, so it can say why it is off.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DsTooltip(
    text: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    // Material's box opens on a press-and-hold only; the hover is this component's own, so the state stays up for as
    // long as the mouse rests and the touch's tooltip is put away by hand.
    val state = rememberTooltipState(isPersistent = true)
    val scope = rememberCoroutineScope()
    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(positioning = TooltipAnchorPosition.Above),
        tooltip = {
            PlainTooltip {
                // The tooltip is a popup, a layout tree of its own: inside a SelectionContainer its words would join
                // that selection, and copying it — sorting its words by place — throws "layouts are not part of the
                // same hierarchy".
                DisableSelection {
                    DsText(
                        text = text,
                        style = DsTheme.typography.caption,
                        color = MaterialTheme.colorScheme.inverseOnSurface,
                    )
                }
            }
        },
        state = state,
        modifier = modifier,
    ) {
        Box(modifier = Modifier.showsOnHover(state = state, scope = scope)) { content() }
    }
}

/** Shows [state] while a mouse rests here, and puts a touch's press-and-hold tooltip away after a moment. */
@OptIn(ExperimentalMaterial3Api::class)
private fun Modifier.showsOnHover(
    state: TooltipState,
    scope: CoroutineScope,
): Modifier {
    return pointerInput(state) {
        var showing: Job? = null
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val isMouse = event.changes.any { change -> change.type == PointerType.Mouse }
                when {
                    isMouse && event.type == PointerEventType.Enter -> {
                        showing?.cancel()
                        showing = scope.launch {
                            delay(HOVER_MS)
                            state.show()
                        }
                    }

                    isMouse && (event.type == PointerEventType.Exit || event.type == PointerEventType.Press) -> {
                        showing?.cancel()
                        state.dismiss()
                    }

                    !isMouse && event.type == PointerEventType.Release -> {
                        scope.launch {
                            delay(TOUCH_MS)
                            state.dismiss()
                        }
                    }
                }
            }
        }
    }
}

/** How long a mouse rests before the tooltip shows. */
private const val HOVER_MS = 500L

/** How long a touch's tooltip stays after the finger lifts, as Material's own. */
private const val TOUCH_MS = 1500L

@DsPreview
@Composable
private fun Preview() {
    DsTooltip(text = "Stop Otto's turn  ⌘.") {
        DsText(text = "Stop", style = DsTheme.typography.label, color = DsTheme.colors.content01)
    }
}
