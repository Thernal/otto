package io.thernal.otto.features.sessions.impl.presentation.view.load.components

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import otto.features.sessions.impl.generated.resources.Res
import otto.features.sessions.impl.generated.resources.load_holding
import otto.features.sessions.impl.generated.resources.load_idle
import otto.features.sessions.impl.generated.resources.load_reported
import otto.features.sessions.impl.generated.resources.load_state_done
import otto.features.sessions.impl.generated.resources.load_state_failed
import otto.features.sessions.impl.generated.resources.load_state_idle
import otto.features.sessions.impl.generated.resources.load_state_needs
import otto.features.sessions.impl.generated.resources.load_state_pending
import otto.features.sessions.impl.generated.resources.load_state_working
import io.thernal.otto.core.designsystem.components.loadrow.DsLoadRow
import io.thernal.otto.core.designsystem.components.state.DsState
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import io.thernal.otto.features.sessions.impl.presentation.view.load.model.LoadRowItem
import kotlinx.collections.immutable.ImmutableList
import org.jetbrains.compose.resources.stringResource

/** Who holds load, and how many agents more hold none. */
@Composable
internal fun LoadHolders(
    holders: ImmutableList<LoadRowItem>,
    idle: Int,
) {
    LoadSectionHead(title = stringResource(Res.string.load_holding), count = holders.size)
    holders.forEachIndexed { index, holder ->
        DsLoadRow(
            state = holder.state,
            stateLabel = holder.state.toLabel(),
            name = holder.name,
            detail = listOf(holder.repo, holder.word).filter { part -> part.isNotEmpty() }.joinToString(" · "),
            points = holder.points,
            reportedLabel = if (holder.isReported) {
                stringResource(Res.string.load_reported)
            } else {
                null
            },
            hasRule = index < holders.lastIndex,
        )
    }
    if (idle > 0) {
        DsText(
            text = stringResource(Res.string.load_idle, idle),
            modifier = Modifier.padding(horizontal = DsTheme.space.gutter, vertical = DsTheme.space.space4),
            style = DsTheme.typography.caption,
            color = DsTheme.colors.content02,
        )
    }
}

@Composable
private fun DsState.toLabel(): String {
    return stringResource(
        when (this) {
            DsState.Needs -> Res.string.load_state_needs
            DsState.Working -> Res.string.load_state_working
            DsState.Pending -> Res.string.load_state_pending
            DsState.Done, DsState.Finished -> Res.string.load_state_done
            DsState.Failed -> Res.string.load_state_failed
            DsState.Idle, DsState.Queued, DsState.Offline, DsState.Stopped -> Res.string.load_state_idle
        },
    )
}
