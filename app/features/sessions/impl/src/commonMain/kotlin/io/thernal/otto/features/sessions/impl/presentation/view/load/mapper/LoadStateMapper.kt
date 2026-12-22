package io.thernal.otto.features.sessions.impl.presentation.view.load.mapper

import io.thernal.otto.features.sessions.impl.presentation.view.load.model.LoadAgreementChoice
import io.thernal.otto.features.sessions.impl.presentation.view.load.model.LoadAgreement
import io.thernal.otto.core.protocol.AGREEMENT_PHONE_TESTS
import io.thernal.otto.core.protocol.AGREEMENT_HEAVY_BUILDS
import io.thernal.otto.core.designsystem.components.loadmeter.DsLoadSegment
import io.thernal.otto.features.sessions.api.domain.model.MachineLoad
import io.thernal.otto.features.sessions.impl.presentation.view.load.contract.LoadState
import io.thernal.otto.features.sessions.impl.presentation.view.load.model.LoadBudget
import io.thernal.otto.features.sessions.impl.presentation.view.load.model.LoadComputer
import io.thernal.otto.features.sessions.impl.presentation.view.load.model.LoadReport
import kotlin.time.Instant
import kotlinx.collections.immutable.toImmutableList
import kotlinx.datetime.TimeZone

/**
 * The load of the computer [chosen], or of the first that reports a budget when it does not (or none is named). Only
 * the computers online at [now] count: an offline one's load is as old as its last word.
 */
internal fun LoadReport.toLoadState(
    now: Instant,
    timeZone: TimeZone,
    chosen: String?,
): LoadState {
    val online = macs.filter { mac -> mac.isOnline(now) }.associateBy { mac -> mac.id }
    val choices = loads
        .filter { load -> load.budget != null }
        .mapNotNull { load -> online[load.macId]?.let { mac -> LoadComputer(macId = mac.id, name = mac.name) } }
        .sortedBy { computer -> computer.name }
    val shown = choices.firstOrNull { computer -> computer.macId == chosen } ?: choices.firstOrNull()
    val reporting = loads.filter { load -> load.macId in online && (shown == null || load.macId == shown.macId) }
    val budgeted = reporting.filter { load -> load.budget != null }
    val budgetedIds = budgeted.map { load -> load.macId }.toSet()
    val holders = toHolderRows(loads = budgeted)
    val running = sessions.count { session -> session.macId in budgetedIds }
    return LoadState(
        chosen = shown?.macId,
        choices = choices.toImmutableList(),
        computers = shown?.name.orEmpty(),
        budget = budgeted.toLoadBudget(),
        holders = holders,
        idle = (running - holders.size).coerceAtLeast(0),
        queue = budgeted.toQueued(),
        accounts = accounts.toLoadAccounts(limits = limits, now = now, timeZone = timeZone),
        memories = reporting.toMemories(computers = online, timeZone = timeZone),
        agreements = toLoadAgreements(),
        agreeChoices = macs.sortedBy { mac -> mac.name }
            .map { mac -> LoadAgreementChoice(macId = mac.id, name = mac.name, testPhone = mac.testPhone) }
            .toImmutableList(),
        agreeVia = shown?.macId ?: online.values.minByOrNull { mac -> mac.name }?.id,
        isLoaded = true,
    )
}

/** Phone tests, then heavy builds, each with the computer it names. */
private fun LoadReport.toLoadAgreements() = listOf(AGREEMENT_PHONE_TESTS, AGREEMENT_HEAVY_BUILDS)
    .map { topic ->
        val on = agreements.firstOrNull { agreement -> agreement.topic == topic }?.on
        LoadAgreement(topic = topic, on = on, computer = macs.firstOrNull { mac -> mac.id == on }?.name)
    }
    .toImmutableList()

private fun List<MachineLoad>.toLoadBudget(): LoadBudget? {
    if (isEmpty()) {
        return null
    }
    return LoadBudget(
        used = sumOf { load -> load.used ?: load.holders.sumOf { holder -> holder.points } },
        budget = sumOf { load -> load.budget ?: 0 },
        segments = flatMap { load -> load.holders }
            .filter { holder -> holder.points > 0 }
            .map { holder -> DsLoadSegment(points = holder.points, weight = holder.points.toLoadWeight()) }
            .toImmutableList(),
    )
}
