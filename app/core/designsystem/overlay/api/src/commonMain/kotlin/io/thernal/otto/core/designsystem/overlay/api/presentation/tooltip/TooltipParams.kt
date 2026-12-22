package io.thernal.otto.core.designsystem.overlay.api.presentation.tooltip

import io.thernal.otto.core.designsystem.overlay.api.domain.placement.OverlayPlacement

/** What an [OverlayTooltip] call asks for; the renderer draws it. */
data class TooltipParams(
    val isVisible: Boolean?,
    val onVisibilityChange: ((Boolean) -> Unit)?,
    val isToggledByAnchor: Boolean,
    val isDismissibleOutside: Boolean,
    val placement: OverlayPlacement,
    val style: TooltipStyle,
)
