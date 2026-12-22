package io.thernal.otto.core.designsystem.components.infosheet

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * One fact: an [icon], a word or two ([label]), its [value] and a line under it ([detail], in the code font when
 * [isDetailCode] — a path). With [onClick] the value is a link.
 */
@Immutable
data class DsInfoRow(
    val icon: ImageVector,
    val label: String,
    val value: String,
    val detail: String? = null,
    val isDetailCode: Boolean = false,
    val onClick: (() -> Unit)? = null,
)
