package io.thernal.otto.features.auth.impl.presentation.view.notify

import io.thernal.otto.features.auth.impl.domain.repository.AuthRepository
import io.thernal.otto.features.auth.impl.presentation.view.notify.contract.NotifyIntent
import dev.mokkery.answering.returns
import dev.mokkery.everySuspend
import dev.mokkery.mock
import dev.mokkery.verify.VerifyMode
import dev.mokkery.verifySuspend
import io.thernal.otto.core.testing.storeTest
import kotlinx.coroutines.test.runTest
import kotlin.test.Test

class NotifyLogicTest {
    @Test
    fun `answering the step records it`() = runTest {
        val authRepository = mock<AuthRepository> { everySuspend { answerNotify() } returns Unit }

        storeTest(Unit, NotifyLogic(authRepository = authRepository)) {
            send(NotifyIntent.Answer)
        }

        verifySuspend(VerifyMode.exactly(1)) { authRepository.answerNotify() }
    }
}
