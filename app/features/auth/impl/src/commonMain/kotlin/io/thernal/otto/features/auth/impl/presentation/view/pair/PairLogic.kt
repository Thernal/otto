package io.thernal.otto.features.auth.impl.presentation.view.pair

import io.thernal.otto.features.auth.impl.domain.model.PairingOutcome
import io.thernal.otto.features.auth.impl.domain.repository.AuthRepository
import io.thernal.otto.features.auth.impl.presentation.view.pair.contract.PairEffect
import io.thernal.otto.features.auth.impl.presentation.view.pair.contract.PairIntent
import io.thernal.otto.features.auth.impl.presentation.view.pair.contract.PairState
import io.thernal.otto.features.auth.impl.presentation.view.pair.form.PairCodeValidator
import otto.features.auth.impl.generated.resources.Res
import otto.features.auth.impl.generated.resources.auth_pair_code_invalid
import otto.features.auth.impl.generated.resources.auth_pair_expired
import otto.features.auth.impl.generated.resources.auth_pair_failed
import otto.features.auth.impl.generated.resources.auth_pair_name_invalid
import otto.features.auth.impl.generated.resources.auth_pair_rejected
import otto.features.auth.impl.generated.resources.auth_pair_rejected_plain
import otto.features.auth.impl.generated.resources.auth_pair_unanswered
import io.thernal.otto.core.domain.safecall.safeCall
import io.thernal.otto.core.protocol.DeviceNames
import io.thernal.otto.core.presentation.api.logic.Logic
import io.thernal.otto.core.presentation.api.store.scope.StoreScope
import io.thernal.otto.core.presentation.api.store.scope.launch
import io.thernal.otto.core.presentation.api.store.scope.setState
import io.thernal.otto.core.presentation.api.string.UiString
import io.thernal.otto.core.presentation.api.string.ui

/**
 * Paired, or signed out by Back, the auth guard takes the user on; pairing again while paired, the view goes back.
 * The scanned link's key id goes with the code, so the Mac's keys are pinned; a typed bare code pins none.
 */
internal class PairLogic(
    private val authRepository: AuthRepository,
) : Logic<PairState, PairIntent, PairEffect> {
    private typealias Scope = StoreScope<PairState, PairEffect>

    override fun Scope.onStart() {
        launch {
            val suggested = safeCall { authRepository.defaultDeviceName() }.getOrNull() ?: return@launch
            setState { copy(suggestedName = suggested, name = name.ifEmpty { suggested }) }
        }
    }

    override fun Scope.onIntent(intent: PairIntent) {
        when (intent) {
            is PairIntent.ChangeName -> changeName(text = intent.text)
            is PairIntent.ChangeCode -> setState { copy(code = intent.text, codeError = null) }
            PairIntent.Submit -> submit()
            is PairIntent.Scan -> scan(text = intent.text)
            PairIntent.Back -> launch { val _ = safeCall { authRepository.signOut() } }
        }
    }

    /** A name over the limit is refused in the field: the text stays as it was and says why. */
    private fun Scope.changeName(text: String) {
        if (text.length > DeviceNames.MAX_LENGTH) {
            setState { copy(nameError = Res.string.auth_pair_name_invalid.ui()) }
        } else {
            setState { copy(name = text, nameError = null) }
        }
    }

    private fun Scope.submit() {
        if (state.isPairing) {
            return
        }
        if (DeviceNames.valid(state.name) == null) {
            setState { copy(nameError = Res.string.auth_pair_name_invalid.ui()) }
            return
        }
        val code = PairCodeValidator.codeOf(state.code)
        if (code == null) {
            setState { copy(codeError = Res.string.auth_pair_code_invalid.ui()) }
            return
        }
        pair(code = code, kid = PairCodeValidator.kidOf(state.code))
    }

    private fun Scope.scan(text: String) {
        if (PairCodeValidator.isAddLink(text)) {
            if (!state.isPairing) {
                emit(PairEffect.AddLink(link = text.trim()))
            }
            return
        }
        val code = PairCodeValidator.codeOf(text) ?: return
        if (state.isPairing || code == state.refusedCode) {
            return
        }
        setState { copy(code = code) }
        pair(code = code, kid = PairCodeValidator.kidOf(text))
    }

    private fun Scope.pair(
        code: String,
        kid: String?,
    ) {
        val name = DeviceNames.valid(state.name) ?: return
        setState { copy(isPairing = true, codeError = null) }
        launch {
            safeCall {
                authRepository.pair(
                    code = code,
                    kid = kid,
                    name = name,
                    isNameChosen = name != state.suggestedName,
                )
            }
                .onSuccess { outcome ->
                    when (outcome) {
                        is PairingOutcome.Paired -> emit(PairEffect.Paired(isKeyPinned = outcome.isKeyPinned))

                        is PairingOutcome.Rejected -> refuse(
                            code = code,
                            message = outcome.reason?.let { reason -> Res.string.auth_pair_rejected.ui(reason) }
                                ?: Res.string.auth_pair_rejected_plain.ui(),
                        )

                        PairingOutcome.Expired -> refuse(code = code, message = Res.string.auth_pair_expired.ui())

                        PairingOutcome.Unanswered -> refuse(code = code, message = Res.string.auth_pair_unanswered.ui())
                    }
                }
                .onFailure { refuse(code = code, message = Res.string.auth_pair_failed.ui()) }
        }
    }

    private fun Scope.refuse(
        code: String,
        message: UiString,
    ) {
        setState { copy(isPairing = false, refusedCode = code) }
        emit(PairEffect.Message(message))
    }
}
