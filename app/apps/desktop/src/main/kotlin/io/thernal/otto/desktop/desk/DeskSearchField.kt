package io.thernal.otto.desktop.desk

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.style.TextOverflow
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.X
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis
import io.thernal.otto.core.designsystem.components.button.DsButtonSize
import io.thernal.otto.core.designsystem.components.button.DsIconButton
import io.thernal.otto.core.designsystem.components.button.emphasis.quiet
import io.thernal.otto.core.designsystem.components.button.size.small
import io.thernal.otto.core.designsystem.components.density.DsDensity
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/** The chat's search: focused when it opens and on each [focusRequests], "<n> of <m>" or the miss at its end, a Clear key, Esc closes it. */
@Composable
internal fun DeskSearchField(
    query: String,
    result: String?,
    onChange: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    focusRequests: Int = 0,
) {
    val style = DsTheme.typography.label
    val focus = remember { FocusRequester() }
    LaunchedEffect(focusRequests) { focus.requestFocus() }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .border(DsTheme.borderWidth.outline, DsTheme.colors.border02, DsTheme.rounding.radiusPill)
            .padding(start = DsTheme.space.space16),
        horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicTextField(
            value = query,
            onValueChange = onChange,
            modifier = Modifier
                .weight(1f)
                .padding(vertical = DsTheme.space.space8)
                .focusRequester(focus)
                .onPreviewKeyEvent { event ->
                    val isEscape = event.type == KeyEventType.KeyDown && event.key == Key.Escape
                    if (isEscape) {
                        onClose()
                    }
                    isEscape
                },
            textStyle = style.copy(color = DsTheme.colors.content01),
            singleLine = true,
            cursorBrush = SolidColor(DsTheme.colors.content01),
            decorationBox = { field ->
                Box {
                    if (query.isEmpty()) {
                        DsText(text = "Search the chat", style = style, color = DsTheme.colors.content03, maxLines = 1)
                    }
                    field()
                }
            },
        )
        if (result != null) {
            DsText(
                text = result,
                style = DsTheme.typography.caption,
                color = DsTheme.colors.content02,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        DsIconButton(
            icon = Lucide.X,
            contentDescription = "Clear search",
            onClick = { if (query.isEmpty()) onClose() else onChange("") },
            emphasis = DsButtonEmphasis.quiet,
            size = DsButtonSize.small,
            density = DsDensity.Desk,
            tooltip = if (query.isEmpty()) "Close search  Esc" else "Clear search",
        )
    }
}
