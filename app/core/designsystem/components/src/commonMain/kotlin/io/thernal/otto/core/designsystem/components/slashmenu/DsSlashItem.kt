package io.thernal.otto.core.designsystem.components.slashmenu

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.vector.ImageVector

/** One option of the "/" menu: its [command] and the [value] it has now. */
@Immutable
data class DsSlashItem(
    val icon: ImageVector,
    val command: String,
    val value: String,
)
