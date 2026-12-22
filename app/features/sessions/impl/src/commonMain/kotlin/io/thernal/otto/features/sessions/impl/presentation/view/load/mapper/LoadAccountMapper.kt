package io.thernal.otto.features.sessions.impl.presentation.view.load.mapper

import io.thernal.otto.core.designsystem.foundation.format.clock
import io.thernal.otto.features.sessions.api.domain.model.Account
import io.thernal.otto.features.sessions.api.domain.model.AccountLimits
import io.thernal.otto.features.sessions.api.domain.model.LimitWindow
import io.thernal.otto.features.sessions.impl.presentation.view.load.model.LoadAccount
import io.thernal.otto.features.sessions.impl.presentation.view.load.model.LoadToday
import io.thernal.otto.features.sessions.impl.presentation.view.load.model.LoadWindow
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toLocalDateTime

/** A window that has reset since it was reported is whole again: nothing was used in the new one yet. */
internal fun List<Account>.toLoadAccounts(
    limits: List<AccountLimits>,
    now: Instant,
    timeZone: TimeZone,
): ImmutableList<LoadAccount> {
    val byAccount = limits.associateBy { limit -> limit.accountId }
    return map { account ->
        val limit = byAccount[account.id]
        LoadAccount(
            id = account.id,
            alias = account.alias,
            fiveHour = limit?.fiveHour?.toLoadWindow(now = now, timeZone = timeZone),
            week = limit?.sevenDay?.toLoadWindow(now = now, timeZone = timeZone),
            today = limit?.toLoadToday(now = now, timeZone = timeZone),
        )
    }
        .toImmutableList()
}

/** The reset reads as a time today, and as a weekday on a later day. */
private fun LimitWindow.toLoadWindow(
    now: Instant,
    timeZone: TimeZone,
): LoadWindow {
    val resetsAt = Instant.fromEpochMilliseconds(resetsAt)
    if (resetsAt <= now) {
        return LoadWindow(used = 0, resets = null)
    }
    val day = resetsAt.toLocalDateTime(timeZone).date
    val resets = if (day == now.toLocalDateTime(timeZone).date) {
        clock(at = resetsAt, timeZone = timeZone)
    } else {
        day.dayOfWeek.name.lowercase().replaceFirstChar { first -> first.uppercase() }
    }
    return LoadWindow(used = usedPercentage.coerceIn(0, FULL), resets = resets)
}

/**
 * The day's allowance, Otto's rules → Load: what was left of the week when the day began over the days left of it,
 * counted from then and rounded up. A day reported before this midnight means nothing was reported today; a week
 * that has reset since its report is a new one, nothing of it reported yet.
 */
private fun AccountLimits.toLoadToday(
    now: Instant,
    timeZone: TimeZone,
): LoadToday? {
    val week = sevenDay ?: return null
    val at = now.toEpochMilliseconds()
    val midnight = now.toLocalDateTime(timeZone).date.atStartOfDayIn(timeZone).toEpochMilliseconds()
    val isOver = week.resetsAt <= at
    val used = if (isOver) {
        0
    } else {
        week.usedPercentage.coerceIn(0, FULL)
    }
    val today = day?.takeIf { day -> !isOver && day.startedAt >= midnight }
    val start = today?.weekUsed?.coerceIn(0, used) ?: used
    // A week that has reset since: the one running now resets at the first of its weekly resets still ahead.
    val resets = if (isOver) {
        week.resetsAt + ((at - week.resetsAt) / WEEK + 1) * WEEK
    } else {
        week.resetsAt
    }
    val from = when {
        today != null -> today.startedAt
        isOver -> maxOf(midnight, resets - WEEK)
        else -> midnight
    }
    val daysLeft = ((resets - from + DAY - 1) / DAY).toInt().coerceAtLeast(1)
    val allowance = (FULL - start).toDouble() / daysLeft
    val spent = if (allowance > 0) {
        ((used - start) * FULL / allowance).roundToInt()
    } else {
        FULL
    }
    return LoadToday(used = spent, allowance = allowance.roundToInt(), daysLeft = daysLeft)
}

private const val FULL = 100
private val DAY = 1.days.inWholeMilliseconds
private val WEEK = 7.days.inWholeMilliseconds
