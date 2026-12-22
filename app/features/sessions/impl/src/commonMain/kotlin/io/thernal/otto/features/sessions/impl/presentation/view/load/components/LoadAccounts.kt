package io.thernal.otto.features.sessions.impl.presentation.view.load.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import otto.features.sessions.impl.generated.resources.Res
import otto.features.sessions.impl.generated.resources.load_accounts
import otto.features.sessions.impl.generated.resources.load_accounts_empty
import otto.features.sessions.impl.generated.resources.load_allowance
import otto.features.sessions.impl.generated.resources.load_days_left
import otto.features.sessions.impl.generated.resources.load_five_hours
import otto.features.sessions.impl.generated.resources.load_no_limits
import otto.features.sessions.impl.generated.resources.load_past
import otto.features.sessions.impl.generated.resources.load_resets
import otto.features.sessions.impl.generated.resources.load_today
import otto.features.sessions.impl.generated.resources.load_week
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.User
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.components.usagebar.DsUsageBar
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import io.thernal.otto.features.sessions.impl.presentation.view.load.model.LoadAccount
import io.thernal.otto.features.sessions.impl.presentation.view.load.model.LoadToday
import io.thernal.otto.features.sessions.impl.presentation.view.load.model.LoadWindow
import kotlinx.collections.immutable.ImmutableList
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Each account's five hours, week and the day's share of the week, marked where Otto starts to hold back. */
@Composable
internal fun LoadAccounts(accounts: ImmutableList<LoadAccount>) {
    val space = DsTheme.space

    LoadSectionHead(title = stringResource(Res.string.load_accounts))
    if (accounts.isEmpty()) {
        DsText(
            text = stringResource(Res.string.load_accounts_empty),
            modifier = Modifier.padding(horizontal = space.gutter),
            style = DsTheme.typography.label,
            color = DsTheme.colors.content02,
        )
        return
    }
    accounts.forEach { account ->
        Column(
            modifier = Modifier.padding(
                start = space.gutter,
                end = space.gutter,
                top = space.space4,
                bottom = space.space12,
            ),
            verticalArrangement = Arrangement.spacedBy(space.space8),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(space.space8),
            ) {
                DsIcon(
                    icon = Lucide.User,
                    contentDescription = null,
                    size = DsTheme.size.iconSm,
                    tint = DsTheme.colors.content02,
                )
                DsText(
                    text = account.alias,
                    style = DsTheme.typography.label.copy(fontWeight = DsTheme.typography.weights.medium),
                )
            }
            if (account.fiveHour == null && account.week == null) {
                DsText(
                    text = stringResource(Res.string.load_no_limits),
                    style = DsTheme.typography.caption,
                    color = DsTheme.colors.content02,
                )
            }
            account.fiveHour?.let { window ->
                Window(label = Res.string.load_five_hours, window = window, mark = FIVE_HOUR_MARK)
            }
            account.week?.let { window -> Window(label = Res.string.load_week, window = window, mark = WEEK_MARK) }
            account.today?.let { today -> Today(today = today) }
        }
    }
}

@Composable
private fun Window(
    label: StringResource,
    window: LoadWindow,
    mark: Int,
) {
    val details = listOfNotNull(
        window.resets?.let { time -> stringResource(Res.string.load_resets, time) },
        if (window.used >= mark) {
            stringResource(Res.string.load_past, mark)
        } else {
            null
        },
    )
    DsUsageBar(
        label = stringResource(label),
        percent = window.used,
        mark = mark,
        detail = details.joinToString(" · ").ifEmpty { null },
    )
}

/** The day's allowance in percent of the week, the days it is shared over, and the gate it passed. */
@Composable
private fun Today(today: LoadToday) {
    val gate = TODAY_GATES.lastOrNull { gate -> today.used >= gate }
    val details = listOfNotNull(
        stringResource(Res.string.load_allowance, today.allowance),
        pluralStringResource(Res.plurals.load_days_left, today.daysLeft, today.daysLeft),
        gate?.let { passed -> stringResource(Res.string.load_past, passed) },
    )
    DsUsageBar(
        label = stringResource(Res.string.load_today),
        percent = today.used,
        mark = TODAY_MARK,
        detail = details.joinToString(" · "),
    )
}

/** The daemon's fixed gates: past them Otto opens nothing new on the account, and halves the budget. */
private const val FIVE_HOUR_MARK = 70
private const val WEEK_MARK = 85

/** Otto's own gates on the day's allowance: no new work of the lowest priority, then only the top priority goes on. */
private const val TODAY_MARK = 70
private const val TODAY_SPENT = 100
private val TODAY_GATES = listOf(TODAY_MARK, TODAY_SPENT)
