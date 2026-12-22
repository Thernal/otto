package io.thernal.otto.desktop.desk

import io.thernal.otto.core.protocol.AGREEMENT_PHONE_TESTS
import io.thernal.otto.core.protocol.AGREEMENT_OWN
import io.thernal.otto.core.protocol.AGREEMENT_HEAVY_BUILDS
import io.thernal.otto.core.designsystem.components.loadmeter.DsLoadSegment
import io.thernal.otto.core.designsystem.components.loadmeter.DsLoadWeight
import io.thernal.otto.core.designsystem.components.state.DsState
import io.thernal.otto.core.designsystem.foundation.format.clock
import io.thernal.otto.core.protocol.LimitWindowDto
import io.thernal.otto.core.protocol.LimitsDto
import io.thernal.otto.core.protocol.LoadDto
import io.thernal.otto.core.protocol.QueuedStartDto
import io.thernal.otto.desktop.board.BoardState
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toLocalDateTime

/**
 * The load at [now] of the computers not [offline] — of computer [only] alone when it is named; [agents] are the
 * board's, [running] on any computer.
 */
internal fun BoardState.toDeskLoad(
    offline: Set<String>,
    agents: List<DeskAgentItem>,
    now: Instant,
    timeZone: TimeZone,
    only: String? = null,
): DeskLoad {
    val loads = board.loads.filterKeys { it !in offline && (only == null || it == only) }
    val budgeted = loads.filterValues { it.budget != null }
    val byRef = agents.associateBy { it.ref }
    val holders = budgeted.flatMap { (mac, load) ->
        load.holders.filter { it.points > 0 }.map { holder ->
            val ref = DeskAgentRef(mac, holder.sessionId)
            val agent = byRef[ref]
            val reported = board.live[mac]?.get(holder.sessionId)?.load
            DeskLoadHolder(
                name = agent?.name ?: holder.sessionId,
                points = holder.points,
                state = agent?.state ?: DsState.Idle,
                stateWord = agent?.stateWord ?: "Idle",
                detail = listOf(agent?.repo.orEmpty(), reported?.word.orEmpty().replaceFirst(WEIGHT_PREFIX, ""))
                    .filter { it.isNotEmpty() }
                    .joinToString(" · "),
                isReported = reported?.src == "reported",
            )
        }
    }
    val running = agents.count { it.ref.macId in budgeted }
    return DeskLoad(
        macId = only,
        used = budgeted.values.sumOf { load -> load.used ?: load.holders.sumOf { it.points } }
            .takeIf { budgeted.isNotEmpty() },
        budget = budgeted.values.sumOf { it.budget ?: 0 }.takeIf { budgeted.isNotEmpty() },
        segments = holders.map { DsLoadSegment(points = it.points, weight = it.points.toLoadWeight()) },
        holders = holders,
        idle = (running - holders.size).coerceAtLeast(0),
        queue = budgeted.values.flatMap { load -> load.queue.map { it.toDeskQueued() } },
        accounts = toDeskAccounts(now, timeZone),
        memories = toDeskMemories(loads, timeZone),
        computers = budgeted.keys.mapNotNull { board.macs[it]?.name }.sorted().joinToString(" · "),
        memoryUsed = (loads[macId] ?: loads.values.firstOrNull())?.memory?.let { PERCENT - it.freePct },
    )
}

/** Each computer's load that says its budget, by name: the Load page shows one, chosen in its head. */
internal fun BoardState.toDeskLoads(
    offline: Set<String>,
    agents: List<DeskAgentItem>,
    now: Instant,
    timeZone: TimeZone,
): List<DeskLoad> = board.loads.filter { (mac, load) -> mac !in offline && load.budget != null }.keys
    .sortedBy { board.macs[it]?.name ?: it }
    .map { mac -> toDeskLoad(offline, agents, now, timeZone, only = mac) }

/** What the managers agreed, each computer named; any computer the database lists can be chosen. */
internal fun BoardState.toDeskAgreements(): DeskAgreements {
    fun agreed(topic: String): DeskAgreement {
        val on = board.agreements[topic]?.on ?: return DeskAgreement()
        val name = when (on) {
            AGREEMENT_OWN -> REPOS_OWN
            else -> board.macs[on]?.name ?: "A computer no longer listed"
        }
        return DeskAgreement(on = on, name = name)
    }
    return DeskAgreements(
        phoneTests = agreed(AGREEMENT_PHONE_TESTS),
        heavyBuilds = agreed(AGREEMENT_HEAVY_BUILDS),
        computers = board.macs.entries.sortedBy { it.value.name }.map { (id, mac) ->
            DeskAgreementChoice(
                id = id,
                name = mac.name,
                caption = mac.testPhone?.let { "Test phone: $it" } ?: "No test phone connected",
            )
        },
    )
}

/** How heavy builds on each repo's own computer read. */
internal const val REPOS_OWN = "The repo's own"

private fun QueuedStartDto.toDeskQueued(): DeskLoadQueued {
    val waits = when (wait) {
        "account" -> "waits for an account"
        "memory" -> "waits for memory"
        else -> at?.let { "at ≤ $it" }
    }
    return DeskLoadQueued(
        name = name,
        detail = listOfNotNull(parentName?.let { "for $it" }, waits).joinToString(" · "),
    )
}

/** One account on two computers is one, by its first alias. */
private fun BoardState.toDeskAccounts(
    now: Instant,
    timeZone: TimeZone,
): List<DeskAccountLoad> = board.macs.values.flatMap { it.aliases.entries }
    .sortedBy { it.key }
    .distinctBy { it.value }
    .map { (alias, id) ->
        val limits = board.limits[id]
        DeskAccountLoad(
            alias = alias,
            fiveHour = limits?.fiveHour?.toDeskWindow(now, timeZone),
            week = limits?.sevenDay?.toDeskWindow(now, timeZone),
            today = limits?.toDeskToday(now, timeZone),
        )
    }

/** A window that has reset since it was reported is whole again. The reset reads as a time today, else a weekday. */
private fun LimitWindowDto.toDeskWindow(
    now: Instant,
    timeZone: TimeZone,
): DeskLoadWindow {
    val resets = Instant.fromEpochMilliseconds(resetsAt)
    if (resets <= now) {
        return DeskLoadWindow(used = 0, resets = null)
    }
    val day = resets.toLocalDateTime(timeZone).date
    val words = if (day == now.toLocalDateTime(timeZone).date) {
        clock(resets, timeZone)
    } else {
        day.dayOfWeek.name.lowercase().replaceFirstChar { it.uppercase() }
    }
    return DeskLoadWindow(used = usedPercentage.coerceIn(0, PERCENT), resets = words)
}

/**
 * The day's allowance, Otto's rules → Load: what was left of the week when the day began over the days left of it,
 * counted from then and rounded up. A day reported before this midnight means nothing was reported today; a week
 * that has reset since its report is a new one, nothing of it reported yet.
 */
private fun LimitsDto.toDeskToday(
    now: Instant,
    timeZone: TimeZone,
): DeskLoadToday? {
    val week = sevenDay ?: return null
    val at = now.toEpochMilliseconds()
    val midnight = now.toLocalDateTime(timeZone).date.atStartOfDayIn(timeZone).toEpochMilliseconds()
    val isOver = week.resetsAt <= at
    val used = if (isOver) {
        0
    } else {
        week.usedPercentage.coerceIn(0, PERCENT)
    }
    val today = day?.takeIf { !isOver && it.startedAt >= midnight }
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
    val allowance = (PERCENT - start).toDouble() / daysLeft
    val spent = if (allowance > 0) {
        ((used - start) * PERCENT / allowance).roundToInt()
    } else {
        PERCENT
    }
    return DeskLoadToday(used = spent, allowance = allowance.roundToInt(), daysLeft = daysLeft)
}

private fun BoardState.toDeskMemories(
    loads: Map<String, LoadDto>,
    timeZone: TimeZone,
): List<DeskMemory> {
    val reporting = loads.filterValues { it.memory != null }
    return reporting.entries.sortedBy { it.key }.mapNotNull { (mac, load) ->
        val memory = load.memory ?: return@mapNotNull null
        val holder = load.slot?.holder?.label
        val since = load.slot?.since?.let { clock(Instant.fromEpochMilliseconds(it), timeZone) }
        DeskMemory(
            computer = board.macs[mac]?.name.takeIf { reporting.size > 1 },
            size = "${memory.usedGb.toGigabytes()} of ${memory.totalGb.toGigabytes()} GB",
            percent = if (memory.totalGb > 0) (memory.usedGb / memory.totalGb * PERCENT).roundToInt() else 0,
            slot = holder?.let { listOfNotNull(it, since).joinToString(" · ") },
        )
    }
}

/** One decimal at most: `21.4`, `32`. */
private fun Double.toGigabytes(): String = ((this * TENTHS).roundToInt() / TENTHS).toString().removeSuffix(".0")

internal fun Int.toLoadWeight(): DsLoadWeight = when {
    this >= HEAVY_POINTS -> DsLoadWeight.Heavy
    this == NORMAL_POINTS -> DsLoadWeight.Normal
    else -> DsLoadWeight.Light
}

/** The daemon starts its word with the weight, which the row already says in points. */
private val WEIGHT_PREFIX = Regex("^(heavy|normal|light) · ")
private const val HEAVY_POINTS = 3
private const val NORMAL_POINTS = 2
private const val PERCENT = 100
private val DAY = 1.days.inWholeMilliseconds
private val WEEK = 7.days.inWholeMilliseconds
private const val TENTHS = 10.0
