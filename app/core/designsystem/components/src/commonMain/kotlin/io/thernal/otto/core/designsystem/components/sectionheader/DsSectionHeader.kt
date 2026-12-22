package io.thernal.otto.core.designsystem.components.sectionheader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * A section's [title] (the label size, medium, quiet), a quiet [meta] beside it, and [end] — a small quiet button — at the
 * end, all on one baseline and centred in the header's height.
 */
@Composable
fun DsSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    meta: String? = null,
    end: (@Composable RowScope.() -> Unit)? = null,
) {
    val typography = DsTheme.typography

    Box(
        modifier = modifier.defaultMinSize(minHeight = DsTheme.size.targetMin),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space10),
        ) {
            DsText(
                text = title,
                modifier = Modifier
                    .alignByBaseline()
                    .semantics { heading() },
                style = typography.label.copy(fontWeight = typography.heading.fontWeight),
                color = DsTheme.colors.content02,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (meta != null) {
                DsText(
                    text = meta,
                    modifier = Modifier
                        .alignByBaseline()
                        .weight(weight = 1f, fill = false),
                    style = typography.label,
                    color = DsTheme.colors.content02,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (end != null) {
                Spacer(modifier = Modifier.weight(1f))
                Row(
                    modifier = Modifier.alignByBaseline(),
                    verticalAlignment = Alignment.CenterVertically,
                    content = end,
                )
            }
        }
    }
}

@DsPreview
@Composable
private fun Preview() {
    DsSectionHeader(title = "What’s left", meta = "5-hour window") {
        DsButton(onClick = {}, emphasis = DsButtonEmphasis.quiet, size = DsButtonSize.small) {
            DsText(text = "Accounts")
        }
    }
}
