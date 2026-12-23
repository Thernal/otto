package io.thernal.otto.features.home.impl.presentation.view.numbers.mapper

import io.thernal.otto.features.home.impl.presentation.mapper.agoOf
import io.thernal.otto.features.home.impl.presentation.view.numbers.contract.NumbersState
import io.thernal.otto.features.home.impl.presentation.view.numbers.model.NumbersGroup
import io.thernal.otto.features.home.impl.presentation.view.numbers.model.NumbersMeter
import io.thernal.otto.features.home.impl.presentation.view.numbers.model.NumbersMeterName
import io.thernal.otto.features.sessions.api.domain.model.Account
import io.thernal.otto.features.sessions.api.domain.model.AccountLimits
import io.thernal.otto.features.sessions.api.domain.model.LimitWindow
import io.thernal.otto.features.sessions.api.domain.model.Mac
import io.thernal.otto.features.sessions.api.domain.model.MachineLoad
import io.thernal.otto.features.sessions.api.domain.model.MachineResources
import kotlin.time.Instant
import kotlinx.collections.immutable.toImmutableList
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/** Each computer's processors, memory, storage, agents and build; each account's five hours, week and the share of today. */
internal fun toNumbersState(
    macs: List<Mac>,
    loads: List<MachineLoad>,
    resources: List<MachineResources>,
    accounts: List<Account>,
    limits: List<AccountLimits>,
    now: Instant,
    zone: TimeZone,
): NumbersState {
    val loadOf = loads.associateBy { load -> load.macId }
    val buildOf = resources.associateBy { resource -> resource.macId }
    val limitOf = limits.associateBy { limit -> limit.accountId }
    val computers = macs.sortedBy { mac -> mac.name.lowercase() }.map { mac ->
        mac.toComputer(load = loadOf[mac.id], resources = buildOf[mac.id], now = now)
    }
    val used = accounts.sortedBy { account -> account.place }.mapNotNull { account ->
        limitOf[account.id]?.let { limit -> account.toAccount(limit = limit, now = now, zone = zone) }
    }
    return NumbersState(computers = computers.toImmutableList(), accounts = used.toImmutableList())
}

private fun Mac.toComputer(
    load: MachineLoad?,
    resources: MachineResources?,
    now: Instant,
): NumbersGroup {
    val cpu = load?.cpuPct?.let { busy ->
        NumbersMeter(name = NumbersMeterName.Cpu, percent = busy, amount = "$busy%")
    }
    val memory = load?.memory?.let { held ->
        NumbersMeter(
            name = NumbersMeterName.Memory,
            percent = percentOf(used = held.usedGb, total = held.totalGb),
            amount = tenths(held.usedGb),
            whole = "${held.totalGb.toInt()} GB",
        )
    }
    val storage = load?.disk?.let { held ->
        NumbersMeter(
            name = NumbersMeterName.Storage,
            percent = percentOf(used = held.usedGb, total = held.totalGb),
            amount = held.usedGb.toInt().toString(),
            whole = "${held.totalGb.toInt()} GB",
        )
    }
    val agents = load?.budget?.let { budget ->
        val running = load.used ?: 0
        NumbersMeter(
            name = NumbersMeterName.Agents,
            percent = percentOf(used = running.toDouble(), total = budget.toDouble()),
            amount = running.toString(),
            whole = budget.toString(),
        )
    }
    return NumbersGroup(
        key = id,
        name = name,
        meters = listOfNotNull(cpu, memory, storage, agents).toImmutableList(),
        building = (resources?.build ?: load?.buildSlot)?.holder?.label,
        offlineSince = if (isOnline(now)) {
            null
        } else {
            agoOf(at = lastSeenAt, now = now)
        },
    )
}

private fun Account.toAccount(
    limit: AccountLimits,
    now: Instant,
    zone: TimeZone,
): NumbersGroup {
    val week = limit.sevenDay
    // Today's share of the week, against a day's even part of it.
    val today = limit.day
        ?.let { day -> week?.usedPercentage?.minus(day.weekUsed) }
        ?.coerceAtLeast(0)
        ?.times(DAYS_IN_WEEK)
    return NumbersGroup(
        key = id,
        name = alias,
        meters = listOfNotNull(
            limit.fiveHour?.toMeter(name = NumbersMeterName.FiveHours, now = now, zone = zone),
            week?.toMeter(name = NumbersMeterName.Week, now = now, zone = zone),
            today?.let { share ->
                NumbersMeter(
                    name = NumbersMeterName.Today,
                    percent = share.coerceAtMost(FULL),
                    amount = "$share%",
                    end = "",
                )
            },
        ).toImmutableList(),
    )
}

private fun LimitWindow.toMeter(
    name: NumbersMeterName,
    now: Instant,
    zone: TimeZone,
): NumbersMeter {
    return NumbersMeter(
        name = name,
        percent = usedPercentage,
        amount = "$usedPercentage%",
        end = resetOf(at = resetsAt, now = now, zone = zone),
    )
}

private fun percentOf(
    used: Double,
    total: Double,
): Int {
    return if (total <= 0) {
        0
    } else {
        (used / total * FULL).toInt()
    }
}

private fun tenths(value: Double): String {
    return ((value * TEN).toInt() / TEN).toString()
}

/** When a window starts again: its clock today, else its weekday. */
private fun resetOf(
    at: Long,
    now: Instant,
    zone: TimeZone,
): String {
    val then = Instant.fromEpochMilliseconds(at).toLocalDateTime(zone)
    val today = now.toLocalDateTime(zone).date
    return if (then.date == today) {
        then.clock()
    } else {
        then.dayOfWeek.name.take(WEEKDAY_LETTERS).lowercase().replaceFirstChar { letter -> letter.uppercase() }
    }
}

private fun LocalDateTime.clock(): String {
    val hours = hour.toString().padStart(length = 2, padChar = '0')
    val minutes = minute.toString().padStart(length = 2, padChar = '0')
    return "$hours:$minutes"
}

private const val FULL = 100
private const val TEN = 10.0
private const val DAYS_IN_WEEK = 7
private const val WEEKDAY_LETTERS = 3
