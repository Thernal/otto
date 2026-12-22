package io.thernal.otto.core.designsystem.components.say.preview

import io.thernal.otto.core.designsystem.components.density.DsDensity
import io.thernal.otto.core.designsystem.components.say.DsSayLanded
import io.thernal.otto.core.designsystem.components.state.DsState
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

internal data class DsSayPreview(
    val title: String,
    val description: String,
    val isOpen: Boolean = false,
    val state: DsState? = null,
    val linkLabel: String? = null,
    val landed: DsSayLanded? = null,
    val density: DsDensity = DsDensity.Touch,
    val keys: ImmutableList<String> = persistentListOf(),
)
