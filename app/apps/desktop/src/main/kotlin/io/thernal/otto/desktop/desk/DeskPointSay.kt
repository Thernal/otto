package io.thernal.otto.desktop.desk

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import io.thernal.otto.core.designsystem.components.button.DsButton
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis
import io.thernal.otto.core.designsystem.components.button.DsButtonSize
import io.thernal.otto.core.designsystem.components.button.emphasis.primary
import io.thernal.otto.core.designsystem.components.button.emphasis.secondary
import io.thernal.otto.core.designsystem.components.button.size.small
import io.thernal.otto.core.designsystem.components.density.DsDensity
import io.thernal.otto.core.designsystem.components.say.DsSay
import io.thernal.otto.core.designsystem.components.say.DsSayCallbacks
import io.thernal.otto.core.designsystem.components.say.DsSayLanded
import io.thernal.otto.core.designsystem.components.state.DsState
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/** The point of an agent's chat as a title, open, marked where the owner landed; its keys under it. */
@Composable
internal fun DeskPointSay(
    point: DeskPoint,
    onKey: (String) -> Unit,
    modifier: Modifier = Modifier,
    isEnabled: Boolean = true,
) {
    var isOpen by remember(point.id) { mutableStateOf(true) }
    val state = when (point.kind) {
        DeskPointKind.Failure -> DsState.Failed
        DeskPointKind.Result -> DsState.Done
        else -> DsState.Needs
    }
    val hasDescription = point.text != null || point.code != null
    DsSay(
        title = point.title,
        isOpen = isOpen,
        callbacks = DsSayCallbacks(onToggle = { isOpen = !isOpen }),
        modifier = modifier.fillMaxWidth(),
        state = state,
        landed = when (point.kind) {
            DeskPointKind.Failure -> DsSayLanded.Failed
            DeskPointKind.Result -> null
            else -> DsSayLanded.Attention
        },
        density = DsDensity.Desk,
        keys = if (point.keys.isEmpty()) {
            null
        } else {
            {
                point.keys.forEach { label ->
                    DsButton(
                        onClick = { onKey(label) },
                        // A failure's way on is the first; Close alone is a plain key.
                        emphasis = if (label == CLOSE_KEY) DsButtonEmphasis.secondary else DsButtonEmphasis.primary,
                        size = DsButtonSize.small,
                        enabled = isEnabled,
                    ) {
                        DsText(text = label)
                    }
                }
            }
        },
        description = if (!hasDescription) {
            null
        } else {
            {
                point.text?.let { DsText(text = it) }
                point.code?.let { code ->
                    SelectionContainer {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(DsTheme.colors.background02, DsTheme.rounding.radiusLg)
                                .horizontalScroll(rememberScrollState())
                                .padding(DsTheme.space.space12),
                        ) {
                            DsText(text = code, style = DsTheme.typography.code, color = DsTheme.colors.content01)
                        }
                    }
                }
            }
        },
    )
}
