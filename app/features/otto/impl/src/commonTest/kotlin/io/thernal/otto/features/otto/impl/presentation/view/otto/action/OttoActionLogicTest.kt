package io.thernal.otto.features.otto.impl.presentation.view.otto.action

import dev.mokkery.answering.calls
import dev.mokkery.answering.returns
import dev.mokkery.every
import dev.mokkery.everySuspend
import dev.mokkery.matcher.any
import dev.mokkery.mock
import io.thernal.otto.core.domain.failure.Failure
import io.thernal.otto.core.testing.StoreTest
import io.thernal.otto.core.testing.storeTest
import io.thernal.otto.features.otto.impl.OttoFixtures
import io.thernal.otto.features.otto.impl.OttoFixtures.OTTO_MAC
import io.thernal.otto.features.otto.impl.domain.model.OttoAction
import io.thernal.otto.features.otto.impl.domain.model.OttoActionBlock
import io.thernal.otto.features.otto.impl.domain.model.OttoActionOutcome
import io.thernal.otto.features.otto.impl.domain.model.OttoActionTrust
import io.thernal.otto.features.otto.impl.domain.model.OttoAssistant
import io.thernal.otto.features.otto.impl.domain.model.OttoAssistantState
import io.thernal.otto.features.otto.impl.domain.repository.OttoRepository
import io.thernal.otto.features.otto.impl.presentation.view.otto.action.contract.OttoActionIntent
import io.thernal.otto.features.otto.impl.presentation.view.otto.action.contract.OttoActionState
import io.thernal.otto.features.otto.impl.presentation.view.otto.action.model.OttoActionBlockItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.action.model.OttoActionOutcomeItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.action.model.OttoActionPhase
import io.thernal.otto.features.otto.impl.presentation.view.otto.action.model.OttoActionTrustItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

class OttoActionLogicTest {
    private val actions = MutableStateFlow(listOf(OttoFixtures.action(expiresAt = NOW + HALF_HOUR)))
    private val ran = mutableListOf<Pair<OttoAction, Map<String, String>>>()
    private val declined = mutableListOf<OttoAction>()
    private var now = NOW
    private var outcome: () -> OttoActionOutcome = { OttoActionOutcome.Taken }
    private var isScreenLockSet = true
    private val ottoRepository = mock<OttoRepository> {
        every { actions() } returns actions
        every { isScreenLockSet() } calls { isScreenLockSet }
        every { assistant() } returns flowOf(
            OttoAssistant(
                macId = OTTO_MAC,
                mac = "Home",
                state = OttoAssistantState.Idle,
                context = null,
                lastLine = null,
                isTyping = false,
            ),
        )
        everySuspend { runAction(any(), any()) } calls { (action: OttoAction, inputs: Map<String, String>) ->
            ran += action to inputs
            outcome()
        }
        everySuspend { declineAction(any()) } calls { (action: OttoAction) ->
            declined += action
            outcome()
        }
    }

    @Test
    fun `an open card shows its time left and is expired once the clock passes it`() = runTest {
        storeTest(OttoActionState(), logic()) {
            skipAll()
            val open = state.cards.getValue("-action")
            assertEquals(OttoActionPhase.Open, open.phase)
            assertEquals(HALF_HOUR_MINUTES, open.minutesLeft)
            assertTrue(open.isDigestMatching)

            now = NOW + HALF_HOUR
            advance(TICK_MILLIS)
            skipAll()

            assertEquals(OttoActionPhase.Expired, state.cards.getValue("-action").phase)
        }
    }

    @Test
    fun `the sheet opens on a card that can run and asks for every input`() = runTest {
        storeTest(OttoActionState(), logic()) {
            skipAll()

            send(OttoActionIntent.Open(id = "-action"))
            skipAll()

            val sheet = assertNotNull(state.sheet)
            assertEquals(setOf("version", "notes"), sheet.invalid)
            assertEquals(OttoFixtures.action().computedDigest, sheet.digest)
        }
    }

    @Test
    fun `a card out of time or with a digest that is not the phone's or on a phone that cannot run it has no sheet`() =
        runTest {
            actions.value = listOf(
                OttoFixtures.action(id = "late", expiresAt = NOW),
                OttoFixtures.action(id = "forged", digest = "0".repeat(DIGEST_LENGTH), expiresAt = NOW + HALF_HOUR),
            )
            storeTest(OttoActionState(), logic()) {
                skipAll()

                send(OttoActionIntent.Open(id = "late"), OttoActionIntent.Open(id = "forged"))
                skipAll()
                assertNull(state.sheet)
                assertFalse(state.cards.getValue("forged").isDigestMatching)
            }
            storeTest(OttoActionState(), logic(isRunAvailable = false)) {
                actions.value = listOf(OttoFixtures.action(expiresAt = NOW + HALF_HOUR))
                skipAll()

                send(OttoActionIntent.Open(id = "-action"))
                skipAll()

                assertNull(state.sheet)
                assertFalse(state.cards.getValue("-action").isRunAvailable)
            }
        }

    @Test
    fun `an input is valid when filled and a text within its limit and a choice among its options`() = runTest {
        storeTest(OttoActionState(), logic()) {
            skipAll()
            send(OttoActionIntent.Open(id = "-action"))
            skipAll()

            send(OttoActionIntent.Input(inputId = "version", value = "2.4.0"))
            skipAll()
            assertEquals(setOf("notes"), invalid())

            send(OttoActionIntent.Input(inputId = "notes", value = "Everything"))
            skipAll()
            assertEquals(setOf("notes"), invalid())

            send(OttoActionIntent.Input(inputId = "notes", value = "Fixes"))
            skipAll()
            assertEquals(emptySet(), invalid())

            send(OttoActionIntent.Input(inputId = "version", value = "v".repeat(TEXT_OVER)))
            skipAll()
            assertEquals(setOf("version"), invalid())
        }
    }

    @Test
    fun `Run with an input missing is stopped on the phone and asks nothing`() = runTest {
        storeTest(OttoActionState(), logic()) {
            skipAll()
            send(OttoActionIntent.Open(id = "-action"), OttoActionIntent.Run)
            skipAll()

            assertEquals(OttoActionOutcomeItem.Blocked(OttoActionBlockItem.InvalidInput), state.sheet?.outcome)
            expectNoItems()
            assertEquals(0, ran.size)
        }
    }

    @Test
    fun `Run sends the card at once with the inputs and the card's own digest and asks nothing`() = runTest {
        storeTest(OttoActionState(), logic()) {
            skipAll()
            fill()
            send(OttoActionIntent.Run)
            skipAll()
            expectNoItems()

            val (action, inputs) = ran.single()
            assertEquals("-action", action.id)
            assertEquals(OttoFixtures.action().computedDigest, action.computedDigest)
            assertEquals(mapOf("version" to "2.4.0", "notes" to "Fixes"), inputs)
            assertEquals(OttoActionOutcomeItem.Taken, state.sheet?.outcome)
            assertFalse(state.sheet?.isSending ?: true)
        }
    }

    @Test
    fun `a phone with no screen lock says so on its cards and opens no sheet and a lock set shows within a tick`() =
        runTest {
            isScreenLockSet = false
            storeTest(OttoActionState(), logic()) {
                skipAll()
                assertFalse(state.cards.getValue("-action").isScreenLockSet)

                send(OttoActionIntent.Open(id = "-action"))
                skipAll()
                assertNull(state.sheet)

                isScreenLockSet = true
                advance(TICK_MILLIS)
                skipAll()
                assertTrue(state.cards.getValue("-action").isScreenLockSet)
            }
        }

    @Test
    fun `a lock taken off since the last tick is told on the card when it is opened`() = runTest {
        storeTest(OttoActionState(), logic()) {
            skipAll()
            assertTrue(state.cards.getValue("-action").isScreenLockSet)

            isScreenLockSet = false
            send(OttoActionIntent.Open(id = "-action"))
            skipAll()

            assertNull(state.sheet)
            assertFalse(state.cards.getValue("-action").isScreenLockSet)
        }
    }

    @Test
    fun `a Run while one is being sent sends nothing more`() = runTest {
        storeTest(OttoActionState(), logic()) {
            skipAll()
            fill()

            send(OttoActionIntent.Run, OttoActionIntent.Run)
            skipAll()
            assertEquals(1, ran.size)
        }
    }

    @Test
    fun `a card that changed while its sheet was open is not run`() = runTest {
        storeTest(OttoActionState(), logic()) {
            skipAll()
            fill()
            val run = OttoFixtures.tagRun().copy(cwd = "~/Documents")
            actions.value = listOf(OttoFixtures.action(run = run, expiresAt = NOW + HALF_HOUR))
            send()
            skipAll()

            send(OttoActionIntent.Run)
            skipAll()

            assertEquals(OttoActionOutcomeItem.Blocked(OttoActionBlockItem.Changed), state.sheet?.outcome)
            assertEquals(0, ran.size)
        }
    }

    @Test
    fun `the Mac's refusal and its silence and a command not sent are shown`() = runTest {
        storeTest(OttoActionState(), logic()) {
            skipAll()
            fill()

            outcome = { OttoActionOutcome.Refused(error = "not open") }
            send(OttoActionIntent.Run)
            skipAll()
            assertEquals(OttoActionOutcomeItem.Refused(error = "not open"), state.sheet?.outcome)

            outcome = { OttoActionOutcome.Blocked(reason = OttoActionBlock.Expired) }
            send(OttoActionIntent.Run)
            skipAll()
            assertEquals(OttoActionOutcomeItem.Blocked(OttoActionBlockItem.Expired), state.sheet?.outcome)

            outcome = { throw Failure(message = "offline") }
            send(OttoActionIntent.Run)
            skipAll()
            assertEquals(OttoActionOutcomeItem.NotSent, state.sheet?.outcome)
        }
    }

    @Test
    fun `Decline closes the card with no check`() = runTest {
        storeTest(OttoActionState(), logic()) {
            skipAll()
            send(OttoActionIntent.Open(id = "-action"), OttoActionIntent.Decline)
            skipAll()

            assertEquals("-action", declined.single().id)
            assertEquals(OttoActionOutcomeItem.Taken, state.sheet?.outcome)
            expectNoItems()
        }
    }

    @Test
    fun `a card the phone cannot vouch for opens to be read and declined but never runs`() = runTest {
        isScreenLockSet = false
        actions.value = listOf(OttoFixtures.action(expiresAt = NOW + HALF_HOUR, trust = OttoActionTrust.Forged))
        storeTest(OttoActionState(), logic()) {
            skipAll()
            assertEquals(OttoActionTrustItem.Forged, state.cards.getValue("-action").trust)

            fill()
            assertNotNull(state.sheet)
            send(OttoActionIntent.Run)
            skipAll()
            assertEquals(OttoActionOutcomeItem.Blocked(OttoActionBlockItem.Unverified), state.sheet?.outcome)
            assertEquals(0, ran.size)

            send(OttoActionIntent.Decline)
            skipAll()
            assertEquals("-action", declined.single().id)
        }
    }

    @Test
    fun `a card the phone cannot vouch for has no sheet on a phone that cannot run cards`() = runTest {
        actions.value = listOf(OttoFixtures.action(expiresAt = NOW + HALF_HOUR, trust = OttoActionTrust.NoPin))
        storeTest(OttoActionState(), logic(isRunAvailable = false)) {
            skipAll()

            send(OttoActionIntent.Open(id = "-action"))
            skipAll()

            assertNull(state.sheet)
        }
    }

    @Test
    fun `closing the sheet drops it and what was typed in it`() = runTest {
        storeTest(OttoActionState(), logic()) {
            skipAll()
            fill()

            send(OttoActionIntent.Close, OttoActionIntent.Open(id = "-action"))
            skipAll()

            assertEquals(0, ran.size)
            assertEquals(setOf("version", "notes"), invalid())
            assertNull(state.sheet?.outcome)
        }
    }

    private fun Store.invalid(): Set<String> {
        return state.sheet?.invalid.orEmpty().toSet()
    }

    private fun Store.fill() {
        send(
            OttoActionIntent.Open(id = "-action"),
            OttoActionIntent.Input(inputId = "version", value = "2.4.0"),
            OttoActionIntent.Input(inputId = "notes", value = "Fixes"),
        )
        skipAll()
    }

    private fun logic(isRunAvailable: Boolean = true): OttoActionLogic {
        return OttoActionLogic(
            ottoRepository = ottoRepository,
            isRunAvailable = isRunAvailable,
            clock = object : Clock {
                override fun now(): Instant {
                    return Instant.fromEpochMilliseconds(now)
                }
            },
        )
    }
}

private typealias Store = StoreTest<OttoActionState, OttoActionIntent, Nothing>

private val HALF_HOUR = 30.minutes.inWholeMilliseconds
private const val NOW = 1_000_000L
private const val HALF_HOUR_MINUTES = 30
private const val TICK_MILLIS = 16_000L
private const val DIGEST_LENGTH = 64
private const val TEXT_OVER = 2_001
