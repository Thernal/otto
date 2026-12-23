package io.thernal.otto.features.home.impl.presentation.view.waiting.contract

import io.thernal.otto.features.home.impl.presentation.view.waiting.model.WaitingReply

sealed interface WaitingIntent {
    data class Answer(
        val askId: String,
        val reply: WaitingReply,
    ) : WaitingIntent

    /** The agent [key] is dealt with, whether it was put off or not. */
    data class Done(
        val key: String,
    ) : WaitingIntent

    /** Everything that finished and was not put off is dealt with. */
    data object DoneAll : WaitingIntent

    /** The agent [key] is put off, or waits with the rest again. */
    data class Later(
        val key: String,
        val isLater: Boolean,
    ) : WaitingIntent

    /** The agent [key] is called [name] everywhere; blank: by its own title again. */
    data class Name(
        val key: String,
        val name: String,
    ) : WaitingIntent
}
