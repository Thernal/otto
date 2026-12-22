package io.thernal.otto.desktop.desk

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import com.composables.icons.lucide.Hammer
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.User
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.components.loadrules.DsLoadRules
import io.thernal.otto.core.designsystem.components.sectionheader.DsSectionHeader
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.components.usagebar.DsUsageBar
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import kotlinx.collections.immutable.persistentListOf

/** Each account's limits and the day's share of its week, each computer's memory and build slot, and the rules. */
@Composable
internal fun DeskLoadLimits(load: DeskLoad) {
    val space = DsTheme.space
    val colors = DsTheme.colors
    val typography = DsTheme.typography

    Column(verticalArrangement = Arrangement.spacedBy(space.space12)) {
        DsSectionHeader(title = "Accounts")
        if (load.accounts.isEmpty()) {
            DsText(text = "A paired computer lists its Claude accounts here.", color = colors.content02)
        }
        load.accounts.forEach { account ->
            Column(verticalArrangement = Arrangement.spacedBy(space.space8)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(space.space8),
                ) {
                    DsIcon(Lucide.User, contentDescription = null, size = DsTheme.size.iconSm, tint = colors.content02)
                    DsText(text = account.alias, style = typography.label.copy(fontWeight = typography.weights.medium))
                }
                if (account.fiveHour == null && account.week == null) {
                    DsText(
                        text = "No limits reported yet: they come with the first answer in a session.",
                        style = typography.caption,
                        color = colors.content02,
                    )
                }
                account.fiveHour?.let { Window("5 hours", it, FIVE_HOUR_MARK) }
                account.week?.let { Window("This week", it, WEEK_MARK) }
                account.today?.let { Today(it) }
            }
        }
    }
    load.memories.forEach { memory ->
        Column(verticalArrangement = Arrangement.spacedBy(space.space8)) {
            DsSectionHeader(title = listOfNotNull("Memory", memory.computer).joinToString(" · "))
            DsUsageBar(
                label = "In use",
                percent = memory.percent,
                mark = MEMORY_MARK,
                detail = listOfNotNull(memory.size, past(memory.percent, MEMORY_MARK)).joinToString(" · "),
            )
            memory.slot?.let { slot ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(space.space6),
                ) {
                    DsIcon(Lucide.Hammer, contentDescription = "Build slot", size = DsTheme.size.iconSm, tint = colors.content02)
                    DsText(text = slot, style = typography.caption, color = colors.content02)
                }
            }
        }
    }
    DsLoadRules(
        title = "Over budget",
        rules = persistentListOf(
            "Otto's own starts wait",
            "Yours always run",
            "5 hours past $FIVE_HOUR_MARK% → nothing new on it",
            "Week past $WEEK_MARK% → budget 4",
            "Today past $TODAY_MARK% → nothing new of the lowest priority",
            "Today past $TODAY_SPENT% → only the top priority goes on",
            "Free memory under ${100 - MEMORY_MARK}% → nothing heavy",
        ),
    )
}

@Composable
private fun Window(
    label: String,
    window: DeskLoadWindow,
    mark: Int,
) {
    val detail = listOfNotNull(window.resets?.let { "resets $it" }, past(window.used, mark))
    DsUsageBar(label = label, percent = window.used, mark = mark, detail = detail.joinToString(" · ").ifEmpty { null })
}

/** The day's allowance in percent of the week, the days it is shared over, and the gate it passed. */
@Composable
private fun Today(today: DeskLoadToday) {
    val days = if (today.daysLeft == 1) "1 day left" else "${today.daysLeft} days left"
    val gate = listOf(TODAY_MARK, TODAY_SPENT).lastOrNull { today.used >= it }
    val detail = listOfNotNull("of ${today.allowance}% of the week", days, gate?.let { "past $it%" })
    DsUsageBar(label = "Today", percent = today.used, mark = TODAY_MARK, detail = detail.joinToString(" · "))
}

private fun past(
    percent: Int,
    mark: Int,
): String? = "past $mark%".takeIf { percent >= mark }

/** The daemon's fixed gates: past them Otto opens nothing new on the account, halves the budget, starts nothing heavy. */
private const val FIVE_HOUR_MARK = 70
private const val WEEK_MARK = 85
private const val MEMORY_MARK = 75

/** Otto's own gates on the day's allowance: no new work of the lowest priority, then only the top priority goes on. */
private const val TODAY_MARK = 70
private const val TODAY_SPENT = 100
