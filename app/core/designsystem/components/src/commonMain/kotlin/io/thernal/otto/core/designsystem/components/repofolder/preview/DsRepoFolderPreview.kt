package io.thernal.otto.core.designsystem.components.repofolder.preview

import io.thernal.otto.core.designsystem.components.density.DsDensity
import io.thernal.otto.core.designsystem.components.state.DsState

internal data class DsRepoFolderPreview(
    val name: String,
    val path: String,
    val count: Int,
    val isOpen: Boolean = true,
    val density: DsDensity = DsDensity.Touch,
    val state: DsState? = null,
    val tag: String? = null,
)
