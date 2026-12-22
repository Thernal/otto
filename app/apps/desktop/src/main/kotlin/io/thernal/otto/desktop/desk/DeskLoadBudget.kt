package io.thernal.otto.desktop.desk

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import io.thernal.otto.core.designsystem.components.loadbanner.DsLoadBanner
import io.thernal.otto.core.designsystem.components.loadbudget.DsLoadBudget
import io.thernal.otto.core.designsystem.components.loadbudget.DsLoadLegend
import io.thernal.otto.core.designsystem.components.loadrow.DsLoadRow
import io.thernal.otto.core.designsystem.components.sectionheader.DsSectionHeader
import io.thernal.otto.core.designsystem.components.state.DsState
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import kotlinx.collections.immutable.toImmutableList

/** The warning while over budget, the budget drawn, who holds it and what Otto holds back. */
@Composable
internal fun DeskLoadBudget(load: DeskLoad) {
    val used = load.used
    val budget = load.budget
    if (used == null || budget == null) {
        DsText(text = "No computer reports its load yet.", color = DsTheme.colors.content02)
        return
    }
    val isOver = used > budget
    if (isOver) {
        val held = load.queue.size
        DsLoadBanner(
            title = "Over budget",
            text = if (held == 0) "Yours still run" else "Yours runs; Otto holds $held",
        )
    }
    DsLoadBudget(
        used = used,
        budget = budget,
        ofBudget = "of $budget",
        status = if (isOver) "over budget" else "budget",
        segments = load.segments.toImmutableList(),
        legend = DsLoadLegend(light = "light 1", normal = "normal 2", heavy = "heavy 3"),
        contentDescription = "Load ${load.words()}",
    )
    Column {
        DsSectionHeader(title = "Holding load", meta = load.holders.size.toString())
        load.holders.forEachIndexed { index, holder ->
            DsLoadRow(
                state = holder.state,
                stateLabel = holder.stateWord,
                name = holder.name,
                detail = holder.detail,
                points = holder.points,
                reportedLabel = "Reported by the agent; the rest Otto estimates".takeIf { holder.isReported },
                hasRule = index < load.holders.lastIndex,
                inset = 0.dp,
            )
        }
        if (load.idle > 0) {
            DsText(text = "+${load.idle} at 0", style = DsTheme.typography.caption, color = DsTheme.colors.content02)
        }
    }
    if (load.queue.isNotEmpty()) {
        Column {
            DsSectionHeader(title = "Otto holds back", meta = load.queue.size.toString())
            load.queue.forEachIndexed { index, start ->
                DsLoadRow(
                    state = DsState.Queued,
                    stateLabel = "Queued",
                    name = start.name,
                    detail = start.detail,
                    hasRule = index < load.queue.lastIndex,
                    inset = 0.dp,
                )
            }
        }
    }
}
