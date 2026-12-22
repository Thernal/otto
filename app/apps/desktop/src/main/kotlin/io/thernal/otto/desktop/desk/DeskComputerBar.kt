package io.thernal.otto.desktop.desk

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import io.thernal.otto.core.designsystem.components.computerline.DsComputerLine
import io.thernal.otto.core.designsystem.components.computerline.DsComputerLoad
import io.thernal.otto.core.designsystem.components.computertabs.DsComputerTab
import io.thernal.otto.core.designsystem.components.density.DsDensity
import kotlinx.collections.immutable.toImmutableList

/**
 * Under "Agents": a tab for each computer when there is more than one, and at the row's end the selected computer's
 * load, which opens the Load page, or when it went quiet. Otto has its own row above: no key for it here.
 */
@Composable
internal fun DeskComputerBar(
    agents: DeskAgents,
    navigator: DeskNavigator,
    modifier: Modifier = Modifier,
) {
    val tabs = agents.tabs
    val selected = navigator.tab ?: return
    val shown = remember(tabs, agents.needs) {
        tabs.map { tab -> tab.toTab(agents.waitingOn(tab.id)) }.toImmutableList()
    }
    DsComputerLine(
        tabs = shown,
        selected = tabs.indexOf(selected).coerceAtLeast(0),
        onSelect = { index -> tabs.getOrNull(index)?.let { navigator.selectComputer(it.id) } },
        offline = if (selected.isOnline) null else "Offline since ${selected.offlineSince.orEmpty()}".trim(),
        load = selected.toLoad(),
        onLoad = { navigator.show(DeskPage.Load) },
        modifier = modifier,
        density = DsDensity.Desk,
    )
}

private fun DeskComputer.toTab(waiting: Int): DsComputerTab = DsComputerTab(
    name = name,
    waiting = waiting,
    isOffline = !isOnline,
    description = when {
        !isOnline -> "$name, offline"
        waiting > 0 -> "$name, $waiting waiting"
        else -> name
    },
)

private fun DeskComputer.toLoad(): DsComputerLoad? {
    val budget = budget ?: return null
    if (!isOnline) {
        return null
    }
    val held = used ?: segments.sumOf { it.points }
    return DsComputerLoad(
        used = held,
        budget = budget,
        segments = segments.toImmutableList(),
        label = "Load",
        description = "Load on $name: $held of $budget",
    )
}
