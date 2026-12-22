package io.thernal.otto.core.designsystem.components.worker.preview

import io.thernal.otto.core.designsystem.components.density.DsDensity
import io.thernal.otto.core.designsystem.components.state.DsState

internal data class DsWorkerRowPreview(
    val state: DsState,
    val task: String,
    val huePlace: Int?,
    val title: String,
    val line: String,
    val account: String,
    val age: String,
    val density: DsDensity = DsDensity.Touch,
    val contextFraction: Float? = null,
)
