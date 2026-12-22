package io.thernal.otto.desktop.desk

import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.X
import io.thernal.otto.core.designsystem.components.button.DsButton
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis
import io.thernal.otto.core.designsystem.components.button.DsButtonSize
import io.thernal.otto.core.designsystem.components.button.DsIconButton
import io.thernal.otto.core.designsystem.components.button.emphasis.quiet
import io.thernal.otto.core.designsystem.components.button.size.small
import io.thernal.otto.core.designsystem.components.density.DsDensity
import io.thernal.otto.core.designsystem.components.markdown.DsMarkdown
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import io.thernal.otto.core.protocol.ChatFileDto
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * A text file read in the app, over the chat: markdown drawn, anything else as plain text. Its content is data —
 * shown, never run — and only its first megabyte is read.
 */
@Composable
internal fun DeskFileViewer(
    file: ChatFileDto,
    source: File,
    onClose: () -> Unit,
    onReveal: () -> Unit,
) {
    val colors = DsTheme.colors
    val read by produceState<DeskFileText?>(initialValue = null, source) {
        value = withContext(Dispatchers.IO) { runCatching { source.readText() }.getOrNull() ?: DeskFileText("", isCut = false) }
    }
    Dialog(onDismissRequest = onClose) {
        // The viewer is opened from inside a message, whose words are one selection; the dialog is a layout tree of its
        // own, so its words joining that selection would throw "layouts are not part of the same hierarchy" on a drag.
        // The file's text is a selection of its own.
        DisableSelection {
            Column(
                modifier = Modifier
                    .widthIn(min = MIN_WIDTH, max = MAX_WIDTH)
                    .heightIn(max = MAX_HEIGHT)
                    .clip(DsTheme.rounding.radiusLg)
                    .background(colors.background01),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = DsTheme.space.space16, vertical = DsTheme.space.space8),
                    horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space8),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DsText(
                        text = file.name,
                        modifier = Modifier.weight(1f),
                        style = DsTheme.typography.heading,
                        color = colors.content01,
                        maxLines = 1,
                        overflow = TextOverflow.MiddleEllipsis,
                    )
                    DsButton(onClick = onReveal, emphasis = DsButtonEmphasis.quiet, size = DsButtonSize.small) { DsText(text = revealWords()) }
                    DsIconButton(
                        icon = Lucide.X,
                        contentDescription = "Close",
                        onClick = onClose,
                        emphasis = DsButtonEmphasis.quiet,
                        size = DsButtonSize.small,
                        density = DsDensity.Desk,
                    )
                }
                Box(modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(DsTheme.space.space16)) {
                    val shown = read
                    when {
                        shown == null -> DsText(text = "Reading…", style = DsTheme.typography.caption, color = colors.content02)
                        file.kind() == DeskFileKind.Markdown -> DsMarkdown(text = shown.text)
                        else -> SelectionContainer { DsText(text = shown.text, style = DsTheme.typography.code, color = colors.content01) }
                    }
                }
                if (read?.isCut == true) {
                    DsText(
                        text = "Showing the first megabyte; open it in ${fileManagerName()} for the rest.",
                        modifier = Modifier.padding(DsTheme.space.space16),
                        style = DsTheme.typography.caption,
                        color = colors.content02,
                    )
                }
            }
        }
    }
}

private val MIN_WIDTH = 480.dp
private val MAX_WIDTH = 820.dp
private val MAX_HEIGHT = 680.dp
