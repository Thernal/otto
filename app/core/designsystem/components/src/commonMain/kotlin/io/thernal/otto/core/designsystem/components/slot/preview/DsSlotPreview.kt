package io.thernal.otto.core.designsystem.components.slot.preview

import io.thernal.otto.core.designsystem.components.density.DsDensity

internal data class DsSlotPreview(
    val name: String,
    val holder: String?,
    val huePlace: Int?,
    val age: String,
    val waiting: Int,
    val density: DsDensity = DsDensity.Touch,
)
