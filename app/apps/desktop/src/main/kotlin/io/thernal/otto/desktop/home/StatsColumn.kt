package io.thernal.otto.desktop.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.composables.icons.lucide.Hammer
import com.composables.icons.lucide.Lucide
import io.thernal.otto.core.designsystem.components.ot.OtHeading
import io.thernal.otto.core.designsystem.components.ot.OtMeter
import io.thernal.otto.core.designsystem.components.ot.OtMeterGroup
import io.thernal.otto.core.designsystem.components.ot.OtMeterNote
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import kotlinx.datetime.TimeZone

/** The right column: each computer's meters, then each account's windows, by maker. */
@Composable
fun StatsColumn(data: HomeData, nowMs: Long, modifier: Modifier = Modifier) {
    val colors = OtTheme.colors
    val zone = remember { TimeZone.currentSystemDefault() }
    Column(
        modifier
            .fillMaxHeight()
            .background(colors.background01)
            .verticalScroll(rememberScrollState())
            .padding(start = OtSpace.s16, end = OtSpace.s16, top = OtSpace.s14, bottom = OtSpace.s16),
        verticalArrangement = Arrangement.spacedBy(OtSpace.s16),
    ) {
        OtHeading("Computers")
        data.computers.forEach { computer -> ComputerMeters(computer, nowMs) }
        if (data.computers.isEmpty()) Quiet("No computer has spoken yet")
        data.accounts.groupBy { it.maker }.forEach { (maker, accounts) ->
            OtHeading(
                text = maker,
                modifier = Modifier.padding(top = OtSpace.s8),
                end = "Resets",
                isOverMeters = true,
            )
            accounts.forEach { account ->
                OtMeterGroup(account.name) {
                    account.fiveHours?.let { OtMeter("5 hours", it, "$it%", isNarrow = true, end = resetOf(account.fiveHoursResets, nowMs, zone)) }
                    account.week?.let { OtMeter("Week", it, "$it%", isNarrow = true, end = resetOf(account.weekResets, nowMs, zone)) }
                    account.today?.let { OtMeter("Today", it.coerceAtMost(PERCENT_MAX), "$it%", isNarrow = true) }
                }
            }
        }
    }
}

@Composable
private fun ComputerMeters(computer: HomeComputer, nowMs: Long) {
    OtMeterGroup(computer.name) {
        if (computer.offlineSince != null) {
            Quiet("Offline since ${agoOf(computer.offlineSince, nowMs)} ago")
            return@OtMeterGroup
        }
        computer.cpu?.let { OtMeter("CPU", it, "$it%") }
        computer.memory?.let { (used, total) -> OtMeter("Memory", percentOf(used, total), "${one(used)} of ${total.toInt()} GB") }
        computer.storage?.let { (used, total) -> OtMeter("Storage", percentOf(used, total), "${used.toInt()} of ${total.toInt()} GB") }
        computer.agents?.let { (used, budget) -> OtMeter("Agents", percentOf(used.toDouble(), budget.toDouble()), "$used of $budget") }
        computer.building?.let { building ->
            OtMeterNote(building, icon = Lucide.Hammer, end = computer.buildingSince?.let { lastedOf(it, nowMs) })
        }
    }
}

@Composable
private fun Quiet(text: String) {
    BasicText(text, style = OtTheme.type.small.copy(color = OtTheme.colors.content05))
}

private fun percentOf(used: Double, total: Double): Int = if (total <= 0) 0 else (used / total * PERCENT_MAX).toInt()

private fun one(value: Double): String = ((value * TENTHS).toInt() / TENTHS).toString()

/** How long something has run: `40s`, `1m 40s`, `1h 5m`. */
private fun lastedOf(since: Long, nowMs: Long): String {
    val seconds = ((nowMs - since) / 1000).coerceAtLeast(0)
    return when {
        seconds < 60 -> "${seconds}s"
        seconds < 3600 -> "${seconds / 60}m ${seconds % 60}s"
        else -> "${seconds / 3600}h ${seconds % 3600 / 60}m"
    }
}

private const val PERCENT_MAX = 100
private const val TENTHS = 10.0
