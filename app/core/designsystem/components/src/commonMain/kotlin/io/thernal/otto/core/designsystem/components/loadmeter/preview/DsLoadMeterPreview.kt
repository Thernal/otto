package io.thernal.otto.core.designsystem.components.loadmeter.preview

import io.thernal.otto.core.designsystem.components.loadmeter.DsLoadSegment
import kotlinx.collections.immutable.ImmutableList

internal data class DsLoadMeterPreview(
    val segments: ImmutableList<DsLoadSegment>,
    val budget: Int = 8,
    val isWide: Boolean = false,
)
