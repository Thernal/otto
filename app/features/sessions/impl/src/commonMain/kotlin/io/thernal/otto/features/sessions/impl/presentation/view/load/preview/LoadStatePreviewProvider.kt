package io.thernal.otto.features.sessions.impl.presentation.view.load.preview

import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import io.thernal.otto.core.designsystem.components.loadmeter.DsLoadSegment
import io.thernal.otto.core.designsystem.components.loadmeter.DsLoadWeight
import io.thernal.otto.core.designsystem.components.state.DsState
import io.thernal.otto.features.sessions.api.domain.model.QueueWait
import io.thernal.otto.features.sessions.impl.presentation.view.load.contract.LoadState
import io.thernal.otto.features.sessions.impl.presentation.view.load.model.LoadAccount
import io.thernal.otto.features.sessions.impl.presentation.view.load.model.LoadBudget
import io.thernal.otto.features.sessions.impl.presentation.view.load.model.LoadMemory
import io.thernal.otto.features.sessions.impl.presentation.view.load.model.LoadQueued
import io.thernal.otto.features.sessions.impl.presentation.view.load.model.LoadRowItem
import io.thernal.otto.features.sessions.impl.presentation.view.load.model.LoadToday
import io.thernal.otto.features.sessions.impl.presentation.view.load.model.LoadWindow
import kotlinx.collections.immutable.persistentListOf

/** Within the budget, over it, and before any computer reports. */
internal class LoadStatePreviewProvider : PreviewParameterProvider<LoadState> {
    private val within = LoadState(
        computers = "Quiet Heron",
        budget = LoadBudget(
            used = 6,
            budget = 8,
            segments = persistentListOf(
                DsLoadSegment(points = 3, weight = DsLoadWeight.Heavy),
                DsLoadSegment(points = 1, weight = DsLoadWeight.Light),
                DsLoadSegment(points = 2, weight = DsLoadWeight.Normal),
            ),
        ),
        holders = persistentListOf(
            LoadRowItem(
                key = "1",
                state = DsState.Working,
                name = "Deep link routes",
                repo = "Otto · app",
                word = "Gradle tests",
                points = 3,
                isReported = false,
            ),
            LoadRowItem(
                key = "2",
                state = DsState.Working,
                name = "Desktop registry",
                repo = "Otto · app",
                word = "editing",
                points = 1,
                isReported = false,
            ),
            LoadRowItem(
                key = "3",
                state = DsState.Working,
                name = "Login flow",
                repo = "recipes",
                word = "reading and testing",
                points = 2,
                isReported = true,
            ),
        ),
        idle = 6,
        queue = persistentListOf(
            LoadQueued(
                key = "q1",
                name = "Desktop routes",
                parentName = "Notification taps",
                wait = QueueWait.Budget,
                startsAt = 5,
            ),
        ),
        accounts = persistentListOf(
            LoadAccount(
                id = "a",
                alias = "Personal",
                fiveHour = LoadWindow(
                    used = 64,
                    resets = "17:00",
                ),
                week = LoadWindow(
                    used = 38,
                    resets = "Monday",
                ),
                today = LoadToday(
                    used = 42,
                    allowance = 15,
                    daysLeft = 4,
                ),
            ),
            LoadAccount(
                id = "b",
                alias = "Work",
                fiveHour = LoadWindow(
                    used = 12,
                    resets = "18:30",
                ),
                week = LoadWindow(
                    used = 20,
                    resets = "Monday",
                ),
                today = LoadToday(
                    used = 18,
                    allowance = 20,
                    daysLeft = 4,
                ),
            ),
        ),
        memories = persistentListOf(
            LoadMemory(
                macId = "m",
                computer = null,
                usedGb = "21.4",
                totalGb = "32",
                percent = 67,
                slot = "Deep link routes · 14:41",
            ),
        ),
        isLoaded = true,
    )

    override val values: Sequence<LoadState> = sequenceOf(
        within,
        within.copy(
            budget = LoadBudget(
                used = 9,
                budget = 8,
                segments = persistentListOf(
                    DsLoadSegment(points = 3, weight = DsLoadWeight.Heavy),
                    DsLoadSegment(points = 3, weight = DsLoadWeight.Heavy),
                    DsLoadSegment(points = 3, weight = DsLoadWeight.Heavy),
                ),
            ),
            accounts = persistentListOf(
                LoadAccount(
                    id = "a",
                    alias = "Personal",
                    fiveHour = LoadWindow(
                        used = 74,
                        resets = "17:00",
                    ),
                    week = LoadWindow(
                        used = 38,
                        resets = "Monday",
                    ),
                    today = LoadToday(
                        used = 104,
                        allowance = 15,
                        daysLeft = 4,
                    ),
                ),
            ),
        ),
        LoadState(isLoaded = true),
    )
}
