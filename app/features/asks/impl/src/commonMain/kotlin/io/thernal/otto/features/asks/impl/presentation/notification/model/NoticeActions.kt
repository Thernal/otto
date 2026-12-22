package io.thernal.otto.features.asks.impl.presentation.notification.model

import io.thernal.otto.core.protocol.AskOptionDto

/** The keys under a notification. */
sealed interface NoticeActions {
    data object None : NoticeActions

    data object Permission : NoticeActions

    data object Reply : NoticeActions

    data class Choices(
        val options: List<AskOptionDto>,
    ) : NoticeActions

    /** A question's [options] as keys; [hasOwnAnswer] adds a field for other words beside them. */
    data class Question(
        val options: List<AskOptionDto>,
        val hasOwnAnswer: Boolean,
    ) : NoticeActions

    data object Open : NoticeActions

    /** Open, and Start again for the failed agent. */
    data class OpenOrStartAgain(
        val macId: String,
        val sessionId: String,
    ) : NoticeActions
}
