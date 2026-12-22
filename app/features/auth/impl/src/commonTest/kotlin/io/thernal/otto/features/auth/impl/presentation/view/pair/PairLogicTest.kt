package io.thernal.otto.features.auth.impl.presentation.view.pair

import io.thernal.otto.features.auth.impl.domain.model.PairingOutcome
import io.thernal.otto.features.auth.impl.domain.repository.AuthRepository
import io.thernal.otto.features.auth.impl.presentation.view.pair.contract.PairEffect
import io.thernal.otto.features.auth.impl.presentation.view.pair.contract.PairIntent
import io.thernal.otto.features.auth.impl.presentation.view.pair.contract.PairState
import otto.features.auth.impl.generated.resources.Res
import otto.features.auth.impl.generated.resources.auth_pair_code_invalid
import otto.features.auth.impl.generated.resources.auth_pair_expired
import otto.features.auth.impl.generated.resources.auth_pair_failed
import otto.features.auth.impl.generated.resources.auth_pair_name_invalid
import otto.features.auth.impl.generated.resources.auth_pair_rejected
import dev.mokkery.answering.returns
import dev.mokkery.answering.throws
import dev.mokkery.everySuspend
import dev.mokkery.matcher.any
import dev.mokkery.mock
import dev.mokkery.verify.VerifyMode
import dev.mokkery.verifySuspend
import io.thernal.otto.core.domain.failure.Failure
import io.thernal.otto.core.presentation.api.string.ui
import io.thernal.otto.core.testing.storeTest
import kotlinx.coroutines.test.runTest
import kotlin.test.Test

class PairLogicTest {
    @Test
    fun `a typed text that is not a code is marked and not sent`() = runTest {
        val authRepository = mock<AuthRepository>()

        storeTest(PairState(name = NAME, suggestedName = NAME), PairLogic(authRepository = authRepository)) {
            send(PairIntent.ChangeCode(SHORT_CODE), PairIntent.Submit)
            expectState { copy(code = SHORT_CODE) }
            expectState { copy(codeError = Res.string.auth_pair_code_invalid.ui()) }
        }
        verifySuspend(VerifyMode.not) { authRepository.pair(any(), any(), any(), any()) }
    }

    @Test
    fun `a paired phone keeps waiting until the guard moves on`() = runTest {
        val authRepository = mock<AuthRepository> {
            everySuspend { pair(CODE, null, NAME, false) } returns PairingOutcome.Paired(isKeyPinned = false)
        }

        storeTest(PairState(name = NAME, suggestedName = NAME), PairLogic(authRepository = authRepository)) {
            send(PairIntent.ChangeCode(CODE), PairIntent.Submit)
            expectState { copy(code = CODE) }
            expectState { copy(isPairing = true) }
            expectEffect(PairEffect.Paired(isKeyPinned = false))
        }
    }

    @Test
    fun `a scanned link pairs with the Mac's key id that pins its keys`() = runTest {
        val authRepository = mock<AuthRepository> {
            everySuspend { pair(CODE, KID, NAME, false) } returns PairingOutcome.Paired(isKeyPinned = true)
        }

        storeTest(PairState(name = NAME, suggestedName = NAME), PairLogic(authRepository = authRepository)) {
            send(PairIntent.Scan(KEYED_LINK))
            expectState { copy(code = CODE) }
            expectState { copy(isPairing = true) }
            expectEffect(PairEffect.Paired(isKeyPinned = true))
        }
    }

    @Test
    fun `a scanned add link pairs nothing and is handed on`() = runTest {
        val authRepository = mock<AuthRepository>()
        val link = "otto://add?device=desk-1&key=KEY&name=Studio&platform=desktop"

        storeTest(PairState(name = NAME, suggestedName = NAME), PairLogic(authRepository = authRepository)) {
            send(PairIntent.Scan(link))
            expectEffect(PairEffect.AddLink(link = link))
        }
        verifySuspend(VerifyMode.not) { authRepository.pair(any(), any(), any(), any()) }
    }

    @Test
    fun `a pasted link keeps its key id`() = runTest {
        val authRepository = mock<AuthRepository> {
            everySuspend { pair(CODE, KID, NAME, false) } returns PairingOutcome.Paired(isKeyPinned = true)
        }

        storeTest(PairState(name = NAME, suggestedName = NAME), PairLogic(authRepository = authRepository)) {
            send(PairIntent.ChangeCode(KEYED_LINK), PairIntent.Submit)
            expectState { copy(code = KEYED_LINK) }
            expectState { copy(isPairing = true) }
            expectEffect(PairEffect.Paired(isKeyPinned = true))
        }
    }

    @Test
    fun `a rejected scan says why and is not tried again while the camera still sees it`() = runTest {
        val authRepository = mock<AuthRepository> {
            everySuspend { pair(CODE, null, NAME, false) } returns PairingOutcome.Rejected(reason = REASON)
        }

        storeTest(PairState(name = NAME, suggestedName = NAME), PairLogic(authRepository = authRepository)) {
            send(PairIntent.Scan(LINK))
            expectState { copy(code = CODE) }
            expectState { copy(isPairing = true) }
            expectState { copy(isPairing = false, refusedCode = CODE) }
            expectEffect(PairEffect.Message(Res.string.auth_pair_rejected.ui(REASON)))
            send(PairIntent.Scan(LINK))
        }
        verifySuspend(VerifyMode.exactly(1)) { authRepository.pair(CODE, null, NAME, false) }
    }

    @Test
    fun `an expired code says so`() = runTest {
        val authRepository = mock<AuthRepository> {
            everySuspend {
                pair(
                    CODE,
                    null,
                    NAME,
                    false,
                )
            } returns PairingOutcome.Expired
        }

        storeTest(PairState(name = NAME, suggestedName = NAME), PairLogic(authRepository = authRepository)) {
            send(PairIntent.Scan(CODE))
            expectState { copy(code = CODE) }
            expectState { copy(isPairing = true) }
            expectState { copy(isPairing = false, refusedCode = CODE) }
            expectEffect(PairEffect.Message(Res.string.auth_pair_expired.ui()))
        }
    }

    @Test
    fun `a failure lets the user try the same code again by hand`() = runTest {
        val authRepository = mock<AuthRepository> {
            everySuspend { pair(CODE, null, NAME, false) } throws Failure(message = "offline")
        }

        storeTest(
            PairState(code = CODE, name = NAME, suggestedName = NAME),
            PairLogic(authRepository = authRepository),
        ) {
            send(PairIntent.Submit)
            expectState { copy(isPairing = true) }
            expectState { copy(isPairing = false, refusedCode = CODE) }
            expectEffect(PairEffect.Message(Res.string.auth_pair_failed.ui()))
            send(PairIntent.Submit)
            expectState { copy(isPairing = true) }
            expectState { copy(isPairing = false, refusedCode = CODE) }
            expectEffect(PairEffect.Message(Res.string.auth_pair_failed.ui()))
        }
    }

    @Test
    fun `a name the owner typed is sent as chosen`() = runTest {
        val authRepository = mock<AuthRepository> {
            everySuspend { pair(CODE, null, "Kitchen phone", true) } returns PairingOutcome.Paired(isKeyPinned = false)
        }

        storeTest(PairState(name = NAME, suggestedName = NAME), PairLogic(authRepository = authRepository)) {
            send(PairIntent.ChangeName("Kitchen phone"), PairIntent.ChangeCode(CODE), PairIntent.Submit)
            expectState { copy(name = "Kitchen phone") }
            expectState { copy(code = CODE) }
            expectState { copy(isPairing = true) }
            expectEffect(PairEffect.Paired(isKeyPinned = false))
        }
    }

    @Test
    fun `a name of 41 characters is refused in the field`() = runTest {
        val authRepository = mock<AuthRepository>()

        storeTest(PairState(name = NAME, suggestedName = NAME), PairLogic(authRepository = authRepository)) {
            send(PairIntent.ChangeName("a".repeat(41)))
            expectState { copy(nameError = Res.string.auth_pair_name_invalid.ui()) }
        }
    }

    @Test
    fun `back signs out`() = runTest {
        val authRepository = mock<AuthRepository> { everySuspend { signOut() } returns Unit }

        storeTest(PairState(name = NAME, suggestedName = NAME), PairLogic(authRepository = authRepository)) {
            send(PairIntent.Back)
        }
        verifySuspend { authRepository.signOut() }
    }
}

private const val CODE = "q3xV9mZr0bTk2LwYp8nHcA"
private const val LINK = "otto://pair?code=$CODE"
private const val KID = "UHT9krFuwzMbIf4SSs3gnQ"
private const val KEYED_LINK = "otto://pair?code=$CODE&kid=$KID"
private const val SHORT_CODE = "K7Q4XP"
private const val REASON = "This Mac is paired with another account"

private const val NAME = "Amber Otter"
