package io.thernal.otto.features.sessions.impl.data.mapper

import io.thernal.otto.core.domain.failure.Failure
import io.thernal.otto.features.commands.api.domain.model.CommandOutcome

/** What the command answered; throws with the computer's reason when it did not do it. */
internal fun CommandOutcome.toOutput(): String {
    val error = when (this) {
        is CommandOutcome.Done -> return output.orEmpty()
        is CommandOutcome.Failed -> error
        is CommandOutcome.Rejected -> error
        CommandOutcome.Unanswered -> "The computer did not answer"
    }
    throw Failure(message = error)
}
