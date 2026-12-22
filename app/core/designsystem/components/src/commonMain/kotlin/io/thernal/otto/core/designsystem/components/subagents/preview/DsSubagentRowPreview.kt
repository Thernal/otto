package io.thernal.otto.core.designsystem.components.subagents.preview

import androidx.compose.runtime.Immutable
import io.thernal.otto.core.designsystem.components.density.DsDensity
import io.thernal.otto.core.designsystem.components.state.DsState

@Immutable
internal data class DsSubagentRowPreview(
    val name: String,
    val line: String,
    val state: DsState,
    val tag: String? = null,
    val density: DsDensity = DsDensity.Touch,
)
