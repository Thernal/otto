package io.thernal.otto.features.sessions.impl.presentation.view.load.components

import androidx.compose.runtime.Composable
import otto.features.sessions.impl.generated.resources.Res
import otto.features.sessions.impl.generated.resources.load_queue
import otto.features.sessions.impl.generated.resources.load_queue_account
import otto.features.sessions.impl.generated.resources.load_queue_at
import otto.features.sessions.impl.generated.resources.load_queue_for
import otto.features.sessions.impl.generated.resources.load_queue_memory
import otto.features.sessions.impl.generated.resources.load_state_queued
import io.thernal.otto.core.designsystem.components.loadrow.DsLoadRow
import io.thernal.otto.core.designsystem.components.state.DsState
import io.thernal.otto.features.sessions.api.domain.model.QueueWait
import io.thernal.otto.features.sessions.impl.presentation.view.load.model.LoadQueued
import kotlinx.collections.immutable.ImmutableList
import org.jetbrains.compose.resources.stringResource

/** What Otto holds back, the first to start first; nothing while it holds nothing. */
@Composable
internal fun LoadQueue(queue: ImmutableList<LoadQueued>) {
    if (queue.isEmpty()) {
        return
    }
    LoadSectionHead(title = stringResource(Res.string.load_queue), count = queue.size)
    queue.forEachIndexed { index, start ->
        DsLoadRow(
            state = DsState.Queued,
            stateLabel = stringResource(Res.string.load_state_queued),
            name = start.name,
            detail = listOfNotNull(
                start.parentName?.let { parent -> stringResource(Res.string.load_queue_for, parent) },
                start.toWaitLine(),
            ).joinToString(" · "),
            hasRule = index < queue.lastIndex,
        )
    }
}

@Composable
private fun LoadQueued.toWaitLine(): String? {
    return when (wait) {
        QueueWait.Account -> stringResource(Res.string.load_queue_account)
        QueueWait.Memory -> stringResource(Res.string.load_queue_memory)
        QueueWait.Budget, null -> startsAt?.let { points -> stringResource(Res.string.load_queue_at, points) }
    }
}
