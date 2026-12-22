package io.thernal.otto.features.auth.impl.presentation.view.signin

import io.thernal.otto.features.auth.impl.domain.repository.AuthRepository
import io.thernal.otto.features.auth.impl.presentation.view.signin.contract.SignInEffect
import io.thernal.otto.features.auth.impl.presentation.view.signin.contract.SignInIntent
import io.thernal.otto.features.auth.impl.presentation.view.signin.contract.SignInState
import otto.features.auth.impl.generated.resources.Res
import otto.features.auth.impl.generated.resources.auth_sign_in_failed
import dev.mokkery.answering.calls
import dev.mokkery.answering.returns
import dev.mokkery.answering.throws
import dev.mokkery.everySuspend
import dev.mokkery.mock
import dev.mokkery.verify.VerifyMode
import dev.mokkery.verifySuspend
import io.thernal.otto.core.domain.failure.Failure
import io.thernal.otto.core.presentation.api.string.ui
import io.thernal.otto.core.testing.storeTest
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.runTest
import kotlin.test.Test

class SignInLogicTest {
    @Test
    fun `a signed in user stays on the key until the guard moves on`() = runTest {
        val authRepository = mock<AuthRepository> { everySuspend { signIn() } returns true }

        storeTest(SignInState(), SignInLogic(authRepository = authRepository)) {
            send(SignInIntent.ContinueWithGoogle)
            expectState { copy(isSigningIn = true) }
        }
    }

    @Test
    fun `closing the sheet lets the user try again`() = runTest {
        val authRepository = mock<AuthRepository> { everySuspend { signIn() } returns false }

        storeTest(SignInState(), SignInLogic(authRepository = authRepository)) {
            send(SignInIntent.ContinueWithGoogle)
            expectState { copy(isSigningIn = true) }
            expectState { copy(isSigningIn = false) }
        }
    }

    @Test
    fun `a failed sign in says so`() = runTest {
        val authRepository = mock<AuthRepository> {
            everySuspend { signIn() } throws Failure(message = "Google sign-in failed")
        }

        storeTest(SignInState(), SignInLogic(authRepository = authRepository)) {
            send(SignInIntent.ContinueWithGoogle)
            expectState { copy(isSigningIn = true) }
            expectState { copy(isSigningIn = false) }
            expectEffect(SignInEffect.Message(Res.string.auth_sign_in_failed.ui()))
        }
    }

    @Test
    fun `a second tap while signing in opens no second sheet`() = runTest {
        val authRepository = mock<AuthRepository> { everySuspend { signIn() } calls { awaitCancellation() } }

        storeTest(SignInState(), SignInLogic(authRepository = authRepository)) {
            send(SignInIntent.ContinueWithGoogle, SignInIntent.ContinueWithGoogle)
            expectState { copy(isSigningIn = true) }
        }
        verifySuspend(VerifyMode.exactly(1)) { authRepository.signIn() }
    }
}
