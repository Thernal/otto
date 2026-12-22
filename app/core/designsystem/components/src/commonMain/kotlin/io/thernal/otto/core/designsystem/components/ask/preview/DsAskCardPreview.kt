package io.thernal.otto.core.designsystem.components.ask.preview

import io.thernal.otto.core.designsystem.components.density.DsDensity

internal data class DsAskCardPreview(
    val task: String,
    val huePlace: Int?,
    val where: String,
    val age: String,
    val title: String,
    val body: String,
    val dismiss: String,
    val go: String,
    val density: DsDensity = DsDensity.Touch,
    val isCode: Boolean = false,
    val isChoice: Boolean = false,
    val isCountdown: Boolean = false,
    val isBusy: Boolean = false,
)
