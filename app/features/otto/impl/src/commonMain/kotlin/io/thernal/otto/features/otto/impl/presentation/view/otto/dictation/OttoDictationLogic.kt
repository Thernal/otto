package io.thernal.otto.features.otto.impl.presentation.view.otto.dictation

import io.thernal.otto.core.domain.failure.Failure
import io.thernal.otto.core.presentation.api.logic.Logic
import io.thernal.otto.core.presentation.api.logic.phase.whileIn
import io.thernal.otto.core.presentation.api.store.scope.StoreScope
import io.thernal.otto.core.presentation.api.store.scope.setState
import io.thernal.otto.features.otto.impl.presentation.view.otto.dictation.contract.OttoDictationEffect
import io.thernal.otto.features.otto.impl.presentation.view.otto.dictation.contract.OttoDictationIntent
import io.thernal.otto.features.otto.impl.presentation.view.otto.dictation.contract.OttoDictationState
import io.thernal.otto.features.sessions.api.domain.repository.SpeechSharedRepository

/**
 * Speech to text into Otto's composer: what is heard goes after the draft as it was, and is sent up as it is heard,
 * until a pause ends it or the owner stops it. Stopped, the draft keeps what was heard so far.
 */
internal class OttoDictationLogic(
    private val speechSharedRepository: SpeechSharedRepository,
) : Logic<OttoDictationState, OttoDictationIntent, OttoDictationEffect> {
    private typealias Scope = StoreScope<OttoDictationState, OttoDictationEffect>

    override fun Scope.onStart() {
        if (!speechSharedRepository.isAvailable) {
            setState { OttoDictationState.Unavailable }
        }
        whileIn(OttoDictationState.Listening::class) { listening ->
            var heard = ""
            try {
                speechSharedRepository.listen().collect { speech ->
                    heard = speech.text
                    emit(OttoDictationEffect.Heard(draft = joined(before = listening.before, heard = speech.text)))
                }
                if (heard.isBlank()) {
                    emit(OttoDictationEffect.NothingHeard)
                }
            } catch (failure: Failure) {
                emit(OttoDictationEffect.Failed(reason = failure.message.orEmpty()))
            }
            setState { OttoDictationState.Idle }
        }
    }

    override fun Scope.onIntent(intent: OttoDictationIntent) {
        when (intent) {
            is OttoDictationIntent.Listen -> setState {
                if (this == OttoDictationState.Idle) {
                    OttoDictationState.Listening(before = intent.draft)
                } else {
                    this
                }
            }

            OttoDictationIntent.Stop -> setState {
                if (this is OttoDictationState.Listening) {
                    OttoDictationState.Idle
                } else {
                    this
                }
            }
        }
    }

    private fun joined(
        before: String,
        heard: String,
    ): String {
        return listOf(before.trimEnd(), heard.trim()).filter(String::isNotEmpty).joinToString(separator = " ")
    }
}
