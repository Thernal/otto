package io.thernal.otto.core.designsystem.components.archiverow

import androidx.compose.runtime.Immutable
import io.thernal.otto.core.designsystem.components.state.DsState

/**
 * A closed chat as the archive lists it: how it ended, its [name], when it closed ([time]), [where] it worked and what
 * came of it ([result]). [model] is its model's letter.
 */
@Immutable
data class DsArchiveEntry(
    val name: String,
    val where: String,
    val time: String,
    val state: DsState,
    val stateDescription: String,
    val result: String? = null,
    val model: String? = null,
    val modelDescription: String = "",
)
