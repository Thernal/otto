package io.thernal.otto.core.designsystem.components.worker.preview

import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import io.thernal.otto.core.designsystem.components.state.DsState
import io.thernal.otto.core.designsystem.components.worker.DsWorkerFoldGroup
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

internal class DsWorkerFoldPreviewProvider : PreviewParameterProvider<ImmutableList<DsWorkerFoldGroup>> {
    override val values: Sequence<ImmutableList<DsWorkerFoldGroup>> = sequenceOf(
        persistentListOf(
            DsWorkerFoldGroup(state = DsState.Working, count = 1),
            DsWorkerFoldGroup(state = DsState.Failed, count = 1),
            DsWorkerFoldGroup(state = DsState.Idle, count = 3),
            DsWorkerFoldGroup(state = DsState.Done, count = 2),
        ),
        persistentListOf(
            DsWorkerFoldGroup(state = DsState.Idle, count = 48),
            DsWorkerFoldGroup(state = DsState.Done, count = 120),
        ),
    )
}
