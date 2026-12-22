package io.thernal.otto.features.sessions.impl.presentation.view.archive.contract

import androidx.compose.runtime.Immutable
import io.thernal.otto.features.sessions.api.domain.model.ArchivedAgent

@Immutable
data class ArchiveCallbacks(
    val onOpen: (ArchivedAgent) -> Unit,
)
