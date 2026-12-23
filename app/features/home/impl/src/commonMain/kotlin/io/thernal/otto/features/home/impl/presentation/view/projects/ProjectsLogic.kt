package io.thernal.otto.features.home.impl.presentation.view.projects

import io.thernal.otto.core.domain.safecall.safeCall
import io.thernal.otto.core.presentation.api.logic.Logic
import io.thernal.otto.core.presentation.api.store.scope.StoreScope
import io.thernal.otto.core.presentation.api.store.scope.launch
import io.thernal.otto.core.presentation.api.store.scope.observe
import io.thernal.otto.core.presentation.api.store.scope.setState
import io.thernal.otto.features.home.impl.domain.repository.HomeRepository
import io.thernal.otto.features.home.impl.domain.repository.NameRepository
import io.thernal.otto.features.home.impl.domain.repository.projectKey
import io.thernal.otto.features.home.impl.presentation.mapper.ticks
import io.thernal.otto.features.home.impl.presentation.view.projects.contract.ProjectsIntent
import io.thernal.otto.features.home.impl.presentation.view.projects.contract.ProjectsState
import io.thernal.otto.features.home.impl.presentation.view.projects.mapper.deviceKey
import io.thernal.otto.features.home.impl.presentation.view.projects.mapper.toProjectsState
import io.thernal.otto.features.sessions.api.domain.repository.SessionSharedRepository
import io.thernal.otto.features.sessions.api.domain.repository.WaitingMarkRepository
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/** Every computer's projects, with the computers the owner opened on this phone. */
internal class ProjectsLogic(
    private val sessionSharedRepository: SessionSharedRepository,
    private val waitingMarkRepository: WaitingMarkRepository,
    private val homeRepository: HomeRepository,
    private val nameRepository: NameRepository,
    private val ticks: Flow<Instant> = ticks(clock = Clock.System),
) : Logic<ProjectsState, ProjectsIntent, Nothing> {
    private typealias Scope = StoreScope<ProjectsState, Nothing>

    override fun Scope.onStart() {
        val projects = combine(
            sessionSharedRepository.sessions(),
            waitingMarkRepository.marks(),
            combine(homeRepository.unfolded(), nameRepository.projects(), ::Pair),
            sessionSharedRepository.macs(),
            ticks,
        ) { sessions, marks, (unfolded, names), macs, now ->
            sessions.toProjectsState(macs = macs, marks = marks, unfolded = unfolded, names = names, now = now)
        }
        observe(projects) { next -> setState { next } }
    }

    override fun Scope.onIntent(intent: ProjectsIntent) {
        when (intent) {
            is ProjectsIntent.Toggle -> launch { homeRepository.toggleFold(deviceKey(intent.macId)) }

            is ProjectsIntent.NameProject -> launch {
                nameRepository.nameProject(
                    key = projectKey(macId = intent.macId, id = intent.id),
                    name = intent.name,
                )
            }

            // One its computer did not take stays as it was, and the owner tries again.
            is ProjectsIntent.NameComputer -> launch {
                val _ = safeCall { nameRepository.nameComputer(macId = intent.macId, name = intent.name) }
            }
        }
    }
}
