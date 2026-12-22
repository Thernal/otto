package io.thernal.otto.core.designsystem.components.zone.preview

import io.thernal.otto.core.designsystem.components.density.DsDensity

internal data class DsZonePreview(
    val count: Int?,
    val isLit: Boolean,
    val density: DsDensity,
    val isStale: Boolean,
)
