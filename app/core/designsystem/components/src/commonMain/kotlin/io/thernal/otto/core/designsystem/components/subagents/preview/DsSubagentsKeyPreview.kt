package io.thernal.otto.core.designsystem.components.subagents.preview

import androidx.compose.runtime.Immutable
import io.thernal.otto.core.designsystem.components.density.DsDensity
import io.thernal.otto.core.designsystem.components.subagents.DsSubagentsStatus

@Immutable
internal data class DsSubagentsKeyPreview(
    val count: Int,
    val waiting: Int,
    val status: DsSubagentsStatus,
    val density: DsDensity = DsDensity.Touch,
)
