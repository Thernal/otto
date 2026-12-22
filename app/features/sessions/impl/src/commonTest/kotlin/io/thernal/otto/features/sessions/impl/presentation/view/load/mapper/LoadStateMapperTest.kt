package io.thernal.otto.features.sessions.impl.presentation.view.load.mapper

import io.thernal.otto.features.sessions.impl.presentation.view.load.model.LoadAgreement
import io.thernal.otto.features.sessions.impl.domain.model.Agreement
import io.thernal.otto.features.sessions.api.domain.model.Account
import io.thernal.otto.features.sessions.api.domain.model.AccountLimits
import io.thernal.otto.features.sessions.api.domain.model.LimitDay
import io.thernal.otto.features.sessions.api.domain.model.LimitWindow
import io.thernal.otto.features.sessions.api.domain.model.LoadHolder
import io.thernal.otto.features.sessions.api.domain.model.Mac
import io.thernal.otto.features.sessions.api.domain.model.MachineLoad
import io.thernal.otto.features.sessions.api.domain.model.MachineMemory
import io.thernal.otto.features.sessions.api.domain.model.QueueWait
import io.thernal.otto.features.sessions.api.domain.model.QueuedStart
import io.thernal.otto.features.sessions.api.domain.model.ResourceHolder
import io.thernal.otto.features.sessions.api.domain.model.ResourceSlot
import io.thernal.otto.features.sessions.impl.presentation.view.load.model.LoadReport
import io.thernal.otto.features.sessions.impl.presentation.view.load.model.LoadToday
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlinx.datetime.TimeZone

class LoadStateMapperTest {
    /** 2026-10-26, a Monday, 07:33 UTC. */
    private val now = Instant.fromEpochMilliseconds(1_793_000_000_000L)
    private val midnight = 1_792_972_800_000L

    @Test
    fun `the online computers' budgets are summed and an offline one's load is left out`() {
        val state = report(
            loads = listOf(load("mac", used = 6, points = listOf(3, 0, 2)), load("off", used = 5, points = listOf(5))),
        ).toLoadState(now = now, timeZone = TimeZone.UTC, chosen = null)

        assertEquals(6, state.budget?.used)
        assertEquals(8, state.budget?.budget)
        assertEquals(listOf(3, 2), state.holders.map { holder -> holder.points })
        assertEquals("Quiet Heron", state.computers)
        assertEquals(listOf("Desktop routes"), state.queue.map { start -> start.name })
    }

    @Test
    fun `the load is the chosen computer's or the first by name while the chosen one does not report`() {
        val report = report(
            loads = listOf(load("mac", used = 6, points = listOf(3)), load("work", used = 1, points = listOf(1))),
        )

        val first = report.toLoadState(now = now, timeZone = TimeZone.UTC, chosen = null)
        val chosen = report.toLoadState(now = now, timeZone = TimeZone.UTC, chosen = "mac")
        val offline = report.toLoadState(now = now, timeZone = TimeZone.UTC, chosen = "off")

        assertEquals(listOf("Amber Otter", "Quiet Heron"), first.choices.map { computer -> computer.name })
        assertEquals("work", first.chosen)
        assertEquals(1, first.budget?.used)
        assertEquals("Quiet Heron", chosen.computers)
        assertEquals(6, chosen.budget?.used)
        assertEquals(listOf(3), chosen.holders.map { holder -> holder.points })
        assertEquals("work", offline.chosen)
    }

    @Test
    fun `memory reads in GB with its share and the build slot with its time`() {
        val memory = report(loads = listOf(load("mac", used = 0, points = emptyList())))
            .toLoadState(now = now, timeZone = TimeZone.UTC, chosen = null)
            .memories
            .single()

        assertEquals("21.4", memory.usedGb)
        assertEquals("32", memory.totalGb)
        assertEquals(67, memory.percent)
        assertNull(memory.computer)
        assertEquals("Tests · 07:33", memory.slot)
    }

    @Test
    fun `a reset reads as a time today and a weekday later and a window already reset is empty`() {
        val accounts = listOf(Account(id = "a", alias = "personal", place = 1))
        val today = accounts.toLoadAccounts(
            limits = listOf(limits(five = window(used = 60, resetsIn = 2.hours), week = window(10, 3.days))),
            now = now,
            timeZone = TimeZone.UTC,
        ).single()
        val past = accounts.toLoadAccounts(
            limits = listOf(limits(five = window(used = 60, resetsIn = (-1).hours), week = null)),
            now = now,
            timeZone = TimeZone.UTC,
        ).single()

        assertEquals("09:33", today.fiveHour?.resets)
        assertEquals("Thursday", today.week?.resets)
        assertEquals(0, past.fiveHour?.used)
        assertNull(past.fiveHour?.resets)
    }

    @Test
    fun `the day's allowance is what was left of the week at midnight over the days left, and what of it is spent`() {
        val week = window(used = 41, resetsIn = 3.days)

        val today = today(limits(five = null, week = week, day = LimitDay(startedAt = midnight, weekUsed = 35)))
        val spent = today(limits(five = null, week = week.copy(usedPercentage = 60), day = LimitDay(midnight, 35)))
        val yesterday = LimitDay(startedAt = midnight - 1.days.inWholeMilliseconds, weekUsed = 20)
        val quiet = today(limits(five = null, week = week, day = yesterday))

        assertEquals(LoadToday(used = 37, allowance = 16, daysLeft = 4), today)
        assertEquals(154, spent?.used)
        assertEquals(LoadToday(used = 0, allowance = 15, daysLeft = 4), quiet)
    }

    @Test
    fun `a week reset since its report is the one running now and no week reported has no day`() {
        val reset = today(limits(five = null, week = window(used = 90, resetsIn = (-1).hours), day = null))
        val longAgo = today(limits(five = null, week = window(used = 90, resetsIn = (-16).days), day = null))

        assertEquals(LoadToday(used = 0, allowance = 14, daysLeft = 7), reset)
        assertEquals(LoadToday(used = 0, allowance = 17, daysLeft = 6), longAgo)
        assertNull(today(limits(five = window(used = 10, resetsIn = 1.hours), week = null)))
    }

    @Test
    fun `no computer saying its budget leaves it unknown`() {
        assertNull(report(loads = emptyList()).toLoadState(now = now, timeZone = TimeZone.UTC, chosen = null).budget)
    }

    @Test
    fun `the agreements name their computers in order, and are sent through the computer shown`() {
        val state = report(loads = listOf(load("work", used = 0, points = emptyList())))
            .copy(
                agreements = listOf(
                    Agreement(topic = "heavyBuilds", on = "own"),
                    Agreement(topic = "phoneTests", on = "off"),
                ),
            )
            .toLoadState(now = now, timeZone = TimeZone.UTC, chosen = null)
        assertEquals(
            listOf(
                LoadAgreement(topic = "phoneTests", on = "off", computer = "Old"),
                LoadAgreement(topic = "heavyBuilds", on = "own", computer = null),
            ),
            state.agreements,
        )
        assertEquals(listOf("Amber Otter", "Old", "Quiet Heron"), state.agreeChoices.map { choice -> choice.name })
        assertEquals("work", state.agreeVia)
        val nothing = report(loads = emptyList()).toLoadState(now = now, timeZone = TimeZone.UTC, chosen = null)
        assertEquals(listOf(null, null), nothing.agreements.map { agreement -> agreement.on })
        assertEquals("work", nothing.agreeVia)
    }

    private fun report(loads: List<MachineLoad>): LoadReport {
        return LoadReport(
            sessions = emptyList(),
            macs = listOf(
                Mac(id = "mac", name = "Quiet Heron", aliases = emptyMap(), lastSeenAt = now.toEpochMilliseconds()),
                Mac(id = "off", name = "Old", aliases = emptyMap(), lastSeenAt = (now - 1.days).toEpochMilliseconds()),
                Mac(id = "work", name = "Amber Otter", aliases = emptyMap(), lastSeenAt = now.toEpochMilliseconds()),
            ),
            accounts = emptyList(),
            limits = emptyList(),
            loads = loads,
        )
    }

    private fun load(
        macId: String,
        used: Int,
        points: List<Int>,
    ): MachineLoad {
        return MachineLoad(
            macId = macId,
            budget = 8,
            used = used,
            holders = points.mapIndexed { index, held -> LoadHolder(sessionId = "s$index", points = held) },
            queue = listOf(
                QueuedStart(
                    name = "Desktop routes",
                    model = null,
                    repo = null,
                    parentName = null,
                    wait = QueueWait.Budget,
                    startsAt = 5,
                ),
            ),
            memory = MachineMemory(usedGb = 21.4, totalGb = 32.0, freePct = 33, pressure = null, swapGb = 0.0),
            buildSlot = ResourceSlot(
                holder = ResourceHolder(taskId = null, label = "Tests"),
                since = now.toEpochMilliseconds(),
                waiting = 0,
            ),
            updatedAt = null,
        )
    }

    private fun window(
        used: Int,
        resetsIn: Duration,
    ): LimitWindow {
        return LimitWindow(usedPercentage = used, resetsAt = (now + resetsIn).toEpochMilliseconds())
    }

    private fun limits(
        five: LimitWindow?,
        week: LimitWindow?,
        day: LimitDay? = null,
    ): AccountLimits {
        return AccountLimits(accountId = "a", fiveHour = five, sevenDay = week, day = day, updatedAt = 0)
    }

    private fun today(limits: AccountLimits): LoadToday? {
        return listOf(Account(id = "a", alias = "personal", place = 1))
            .toLoadAccounts(limits = listOf(limits), now = now, timeZone = TimeZone.UTC)
            .single()
            .today
    }
}
