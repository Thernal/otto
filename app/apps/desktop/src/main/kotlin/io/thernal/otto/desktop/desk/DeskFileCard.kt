package io.thernal.otto.desktop.desk

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.File
import com.composables.icons.lucide.FileText
import com.composables.icons.lucide.FolderOpen
import com.composables.icons.lucide.Image
import com.composables.icons.lucide.Lucide
import io.thernal.otto.core.daemon.DaemonFiles
import io.thernal.otto.core.daemon.HostOs
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis
import io.thernal.otto.core.designsystem.components.button.DsButtonSize
import io.thernal.otto.core.designsystem.components.button.DsIconButton
import io.thernal.otto.core.designsystem.components.button.emphasis.quiet
import io.thernal.otto.core.designsystem.components.button.size.small
import io.thernal.otto.core.designsystem.components.density.DsDensity
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import io.thernal.otto.core.protocol.ChatFileDto

/**
 * A file handed to the owner, as a card: its type, name, size and the sender's line. A press opens this Mac's copy —
 * text in the app, a PDF or a picture with the system, anything else shown in its folder, never run; the folder key shows
 * it there too. A copy the owner cleaned from the cache says so instead.
 */
@Composable
internal fun DeskFileCard(
    file: ChatFileDto,
    time: String,
    modifier: Modifier = Modifier,
    files: DaemonFiles = DaemonFiles.current,
) {
    val colors = DsTheme.colors
    val kind = file.kind()
    var isGone by remember(file.fileId) { mutableStateOf(!file.isHere(files)) }
    var viewing by remember(file.fileId) { mutableStateOf(false) }
    val open: () -> Unit = {
        val local = file.localFile(files)?.takeIf { it.isFile }
        when {
            local == null -> isGone = true
            kind == DeskFileKind.Markdown || kind == DeskFileKind.Text -> viewing = true
            kind == DeskFileKind.Pdf || kind == DeskFileKind.Image -> openWithSystem(local)
            // Any other type may be one the system runs when opened (`.command`, `.app`, `.jar`): its folder shows it instead.
            else -> revealInFolder(local)
        }
    }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(DsTheme.space.space4)) {
        Row(
            modifier = Modifier
                .widthIn(max = MAX_WIDTH)
                .clip(DsTheme.rounding.radiusMd)
                .background(colors.background02)
                .clickable(enabled = !isGone, onClick = open)
                .padding(start = DsTheme.space.space10, end = DsTheme.space.space4, top = DsTheme.space.space8, bottom = DsTheme.space.space8),
            horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space10),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DsIcon(
                icon = when (kind) {
                    DeskFileKind.Markdown, DeskFileKind.Text -> Lucide.FileText
                    DeskFileKind.Image -> Lucide.Image
                    else -> Lucide.File
                },
                contentDescription = null,
                size = DsTheme.size.iconMd,
                tint = if (isGone) colors.content03 else colors.content02,
            )
            Column(modifier = Modifier.weight(1f, fill = false)) {
                DsText(
                    text = file.name,
                    style = DsTheme.typography.label,
                    color = if (isGone) colors.content02 else colors.content01,
                    maxLines = 1,
                    overflow = TextOverflow.MiddleEllipsis,
                )
                file.title?.takeIf(String::isNotBlank)?.let {
                    DsText(text = it, style = DsTheme.typography.caption, color = colors.content02, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                DsText(
                    text = if (isGone) "Gone from this computer's cache" else "${kind.label} · ${sizeOf(file.size)}",
                    style = DsTheme.typography.caption,
                    color = colors.content02,
                    maxLines = 1,
                )
            }
            if (!isGone) {
                DsIconButton(
                    icon = Lucide.FolderOpen,
                    contentDescription = "Show ${file.name} in ${if (HostOs.current == HostOs.MacOs) "Finder" else "folder"}",
                    onClick = { file.localFile(files)?.let(::revealInFolder) },
                    emphasis = DsButtonEmphasis.quiet,
                    size = DsButtonSize.small,
                    density = DsDensity.Desk,
                )
            }
        }
        DsText(text = time, style = DsTheme.typography.caption, color = colors.content02)
    }
    val local = file.localFile(files)
    if (viewing && local != null) {
        DeskFileViewer(file = file, source = local, onClose = { viewing = false }, onReveal = { revealInFolder(local) })
    }
}

private val MAX_WIDTH = 360.dp
