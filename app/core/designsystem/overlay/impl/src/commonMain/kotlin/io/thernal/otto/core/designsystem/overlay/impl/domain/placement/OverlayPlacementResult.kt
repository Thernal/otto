package io.thernal.otto.core.designsystem.overlay.impl.domain.placement

import io.thernal.otto.core.designsystem.overlay.api.domain.placement.OverlayPlacement

data class OverlayPlacementResult(
    val x: Int,
    val y: Int,
    val placement: OverlayPlacement,
)
