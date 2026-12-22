package io.thernal.otto.core.designsystem.components.choices

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import io.thernal.otto.core.designsystem.components.button.DsButton
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis
import io.thernal.otto.core.designsystem.components.button.DsButtonSize
import io.thernal.otto.core.designsystem.components.button.emphasis.quiet
import io.thernal.otto.core.designsystem.components.button.size.small
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/** A stuck screen's own question, and the key that sends it Esc. */
@Composable
internal fun ChoicesHead(
    question: String,
    escapeLabel: String?,
    onEscape: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .defaultMinSize(minHeight = DsTheme.frame.keyDesk)
            .padding(start = DsTheme.space.space8),
        horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DsText(
            text = question,
            modifier = Modifier
                .weight(1f)
                .semantics { heading() },
            style = DsTheme.typography.caption,
            color = DsTheme.colors.content02,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (escapeLabel != null) {
            DsButton(onClick = onEscape, emphasis = DsButtonEmphasis.quiet, size = DsButtonSize.small) {
                DsText(text = escapeLabel)
            }
        }
    }
}
