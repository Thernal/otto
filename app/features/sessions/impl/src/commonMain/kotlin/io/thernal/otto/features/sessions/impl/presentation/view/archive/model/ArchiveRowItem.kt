package io.thernal.otto.features.sessions.impl.presentation.view.archive.model

import androidx.compose.runtime.Immutable
import io.thernal.otto.core.designsystem.components.archiverow.DsArchiveEntry
import io.thernal.otto.features.sessions.api.domain.model.ArchivedAgent

@Immutable
data class ArchiveRowItem(
    val key: String,
    val agent: ArchivedAgent,
    val entry: DsArchiveEntry,
)
