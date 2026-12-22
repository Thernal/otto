package io.thernal.otto.desktop.desk

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/** The files put on the message not sent yet, each with its × . */
@Composable
internal fun DeskOutgoingRow(
    files: List<DeskOutgoing>,
    onRemove: (DeskOutgoing) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space8),
    ) {
        files.forEach { file ->
            val isImage = file is DeskOutgoing.Picture || file.name.substringAfterLast('.').lowercase() in PICTURES
            val picture by rememberPicture(key = file) { if (isImage) file.bytes() else null }
            DeskFileChip(name = file.name, size = sizeOf(file.size), picture = picture, onRemove = { onRemove(file) })
        }
    }
}

private val PICTURES = setOf("png", "jpg", "jpeg", "gif", "webp", "bmp")
