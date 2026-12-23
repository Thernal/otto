package io.thernal.otto.features.otto.impl.presentation.view.otto

import dev.mokkery.answering.returns
import dev.mokkery.answering.throws
import dev.mokkery.every
import dev.mokkery.everySuspend
import dev.mokkery.matcher.any
import dev.mokkery.mock
import dev.mokkery.verify.VerifyMode
import dev.mokkery.verifySuspend
import io.thernal.otto.core.presentation.api.string.ui
import io.thernal.otto.core.testing.storeTest
import io.thernal.otto.features.otto.impl.domain.model.OttoAssistant
import io.thernal.otto.features.otto.impl.domain.model.OttoAssistantState
import io.thernal.otto.features.otto.impl.domain.model.OttoManager
import io.thernal.otto.features.otto.impl.domain.repository.OttoRepository
import io.thernal.otto.features.otto.impl.presentation.view.otto.contract.OttoEffect
import io.thernal.otto.features.otto.impl.presentation.view.otto.contract.OttoIntent
import io.thernal.otto.features.otto.impl.presentation.view.otto.contract.OttoState
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoPhase
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoPlace
import io.thernal.otto.features.sessions.api.domain.model.Mac
import io.thernal.otto.features.sessions.api.domain.repository.SessionSharedRepository
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import otto.features.otto.impl.generated.resources.Res
import otto.features.otto.impl.generated.resources.otto_not_run

class OttoLogicTest {
    private val assistant = MutableStateFlow<OttoAssistant?>(null)
    private val managers = MutableStateFlow(
        listOf(manager(macId = "work", isCurrent = false), manager(macId = "home", isCurrent = true)),
    )
    private val ottoRepository = mock<OttoRepository> {
        every { assistant() } returns assistant
        every { managers() } returns managers
        everySuspend { chooseManager(any()) } returns Unit
    }
    private val sessionSharedRepository = mock<SessionSharedRepository> {
        every { macs() } returns flowOf(
            listOf(Mac(id = "home", name = "Home", aliases = emptyMap(), lastSeenAt = NOW.toEpochMilliseconds())),
        )
    }

    private fun logic(): OttoLogic {
        return OttoLogic(
            ottoRepository = ottoRepository,
            sessionSharedRepository = sessionSharedRepository,
            timeZone = { TimeZone.UTC },
            ticks = flowOf(NOW),
        )
    }

    @Test
    fun `Otto's own window is shown where it runs in one also while no session runs there`() = runTest {
        assistant.value = otto(sessionId = null, state = OttoAssistantState.Starting)
        storeTest(OttoState(), logic()) {
            testScheduler.runCurrent()
            skipAll()
            assertEquals(OttoPlace.Terminal(macId = "home", sessionId = null), state.place)
            assertEquals(OttoPhase.Starting to "Home", state.phase to state.mac?.name)

            assistant.value = otto(sessionId = "s1", state = OttoAssistantState.Idle)
            testScheduler.runCurrent()
            skipAll()
            assertEquals(OttoPlace.Terminal(macId = "home", sessionId = "s1"), state.place)
        }
    }

    @Test
    fun `with no window and no word of Otto there is nothing to show`() = runTest {
        storeTest(OttoState(), logic()) {
            testScheduler.runCurrent()
            assertEquals(OttoPlace.Unknown, state.place)
            advance(3_001)
            testScheduler.runCurrent()
            skipAll()
            assertEquals(OttoPlace.Nowhere to OttoPhase.Offline, state.place to state.phase)

            assistant.value = otto(sessionId = "s1", state = OttoAssistantState.Idle).copy(hasWindow = false)
            testScheduler.runCurrent()
            skipAll()
            assertEquals(OttoPlace.Nowhere to OttoPhase.Idle, state.place to state.phase)
        }
    }

    @Test
    fun `every computer's Otto is listed with the current first and one chosen is the page's`() = runTest {
        storeTest(OttoState(), logic()) {
            testScheduler.runCurrent()
            skipAll()
            assertEquals(listOf("home", "work"), state.managers.map { manager -> manager.macId })

            send(OttoIntent.OpenManagers)
            send(OttoIntent.ChooseManager(macId = "home"))
            send(OttoIntent.ChooseManager(macId = "work"))
            testScheduler.runCurrent()
            skipAll()
            assertEquals(false, state.isChoosingManager)
            verifySuspend(VerifyMode.not) { ottoRepository.chooseManager(macId = "home") }
            verifySuspend(VerifyMode.exactly(1)) { ottoRepository.chooseManager(macId = "work") }
        }
    }

    @Test
    fun `a command Otto's computer did not take is told of`() = runTest {
        everySuspend { ottoRepository.interrupt() } throws IllegalStateException("off")
        storeTest(OttoState(), logic()) {
            testScheduler.runCurrent()
            skipAll()
            send(OttoIntent.Interrupt)
            expectEffect(OttoEffect.Message(text = Res.string.otto_not_run.ui()))
        }
    }

    private fun otto(
        sessionId: String?,
        state: OttoAssistantState,
    ): OttoAssistant {
        return OttoAssistant(
            macId = "home",
            mac = "Home",
            state = state,
            context = null,
            lastLine = null,
            isTyping = false,
            sessionId = sessionId,
            hasWindow = true,
        )
    }

    private fun manager(
        macId: String,
        isCurrent: Boolean,
    ): OttoManager {
        return OttoManager(
            macId = macId,
            computer = macId,
            state = OttoAssistantState.Idle,
            lastLine = null,
            updatedAt = 0,
            waiting = 0,
            isCurrent = isCurrent,
        )
    }
}

private val NOW = Instant.fromEpochMilliseconds(1_800_000_000_000)
