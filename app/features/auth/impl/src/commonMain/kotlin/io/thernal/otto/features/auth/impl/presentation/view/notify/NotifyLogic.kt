package io.thernal.otto.features.auth.impl.presentation.view.notify

import io.thernal.otto.features.auth.impl.domain.repository.AuthRepository
import io.thernal.otto.features.auth.impl.presentation.view.notify.contract.NotifyIntent
import io.thernal.otto.core.domain.safecall.safeCall
import io.thernal.otto.core.presentation.api.logic.Logic
import io.thernal.otto.core.presentation.api.store.scope.StoreScope
import io.thernal.otto.core.presentation.api.store.scope.launch

/** The permission is the screen's; once the step is answered, the auth guard takes the user home. */
internal class NotifyLogic(
    private val authRepository: AuthRepository,
) : Logic<Unit, NotifyIntent, Nothing> {
    private typealias Scope = StoreScope<Unit, Nothing>

    override fun Scope.onIntent(intent: NotifyIntent) {
        when (intent) {
            NotifyIntent.Answer -> launch { val _ = safeCall { authRepository.answerNotify() } }
        }
    }
}
