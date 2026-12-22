package io.thernal.otto.core.designsystem.components.worker

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.vector.ImageVector

/** The wide worker row's stop key: its [icon], named [description], and what a press does. */
@Immutable
data class DsWorkerStop(
    val icon: ImageVector,
    val description: String,
    val onClick: () -> Unit,
)
