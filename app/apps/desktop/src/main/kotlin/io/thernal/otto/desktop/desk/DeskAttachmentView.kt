package io.thernal.otto.desktop.desk

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import io.thernal.otto.core.daemon.DaemonFiles
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import io.thernal.otto.core.protocol.ChatAttachment
import java.awt.Desktop
import java.io.File

/**
 * A file the owner sent, as its bubble: a picture shown as it is, any other file as a chip with its name and size.
 * A press opens it; a file no longer on this Mac is named without a size.
 */
@Composable
internal fun DeskAttachmentView(
    attachment: ChatAttachment,
    modifier: Modifier = Modifier,
) {
    val file = remember(attachment.path) { DaemonFiles.current.file(attachment.path) }
    val picture by rememberPicture(key = attachment.path) { if (attachment.isImage && file.isFile) file.readBytes() else null }
    val open: () -> Unit = { runCatching { Desktop.getDesktop().open(file) } }
    val shown = picture
    if (shown != null) {
        Image(
            bitmap = shown,
            contentDescription = attachment.name,
            contentScale = ContentScale.Fit,
            modifier = modifier
                .widthIn(max = PICTURE_WIDTH)
                .heightIn(max = PICTURE_HEIGHT)
                .clip(DsTheme.rounding.radiusMd)
                .clickable { open() },
        )
        return
    }
    DeskFileChip(
        name = attachment.name,
        size = file.takeIf(File::isFile)?.let { sizeOf(it.length()) },
        picture = null,
        modifier = modifier,
        onOpen = open.takeIf { file.isFile },
    )
}

private val PICTURE_WIDTH = 280.dp
private val PICTURE_HEIGHT = 220.dp
