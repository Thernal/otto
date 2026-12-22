package io.thernal.otto.core.designsystem.overlay.impl.presentation.tooltip

import androidx.compose.runtime.Composable
import io.thernal.otto.core.designsystem.overlay.api.domain.placement.OverlayPlacement
import io.thernal.otto.core.designsystem.overlay.api.presentation.tooltip.TooltipStyle
import io.thernal.otto.core.designsystem.overlay.impl.presentation.anchor.OverlayAnchorId

internal class TooltipEntry(
    val anchorId: OverlayAnchorId,
    val onDismissRequest: () -> Unit,
    val isVisible: Boolean,
    val isDismissibleOutside: Boolean,
    val placement: OverlayPlacement,
    val style: TooltipStyle,
    val showToken: Int,
    val content: @Composable () -> Unit,
)
