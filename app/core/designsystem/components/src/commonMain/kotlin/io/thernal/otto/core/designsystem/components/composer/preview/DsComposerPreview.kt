package io.thernal.otto.core.designsystem.components.composer.preview

import io.thernal.otto.core.designsystem.components.density.DsDensity

internal data class DsComposerPreview(
    val text: String,
    val density: DsDensity = DsDensity.Touch,
)
