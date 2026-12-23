package io.thernal.otto.features.home.impl.presentation.view.waiting.model

import androidx.compose.runtime.Immutable
import io.thernal.otto.features.home.impl.presentation.model.Ago

/** A file an agent handed the owner, not opened yet; [title] is what it said of it. */
@Immutable
data class WaitingFile(
    val fileId: String,
    val name: String,
    val title: String?,
    val ago: Ago,
)
