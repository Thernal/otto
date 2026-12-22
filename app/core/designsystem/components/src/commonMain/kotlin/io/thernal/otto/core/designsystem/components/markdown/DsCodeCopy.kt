package io.thernal.otto.core.designsystem.components.markdown

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.vector.ImageVector

/** A code well's copy key: [icon] until the code is copied, [doneIcon] for a moment after; [label] names the key. */
@Immutable
data class DsCodeCopy(
    val icon: ImageVector,
    val doneIcon: ImageVector,
    val label: String,
)
