package io.thernal.otto.features.sessions.impl.presentation.view.load.model

import io.thernal.otto.features.sessions.api.domain.model.QueueWait

/** A start Otto holds back, for [parentName], until [wait] clears: for the budget, at [startsAt] points or under. */
data class LoadQueued(
    val key: String,
    val name: String,
    val parentName: String?,
    val wait: QueueWait?,
    val startsAt: Int?,
)
