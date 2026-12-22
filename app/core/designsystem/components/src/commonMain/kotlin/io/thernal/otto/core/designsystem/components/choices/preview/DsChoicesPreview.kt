package io.thernal.otto.core.designsystem.components.choices.preview

import io.thernal.otto.core.designsystem.components.choices.DsChoice
import io.thernal.otto.core.designsystem.components.density.DsDensity
import kotlinx.collections.immutable.ImmutableList

internal data class DsChoicesPreview(
    val question: String,
    val choices: ImmutableList<DsChoice>,
    val selected: Int = 0,
    val escapeLabel: String? = null,
    val hint: String? = null,
    val density: DsDensity = DsDensity.Touch,
)
