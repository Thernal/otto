package io.thernal.otto.core.designsystem.components.gauge.preview

import io.thernal.otto.core.designsystem.components.density.DsDensity

internal data class DsGaugePreview(
    val name: String,
    val number: String,
    val fiveLeft: Float,
    val weekLeft: Float,
    val reset: String,
    val isOut: Boolean = false,
    val density: DsDensity = DsDensity.Touch,
)
