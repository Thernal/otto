package io.thernal.otto.features.home.impl.presentation.view.waiting.mapper

import io.thernal.otto.features.home.impl.presentation.mapper.agoOf
import io.thernal.otto.features.home.impl.presentation.view.waiting.model.WaitingRequest
import io.thernal.otto.features.people.api.domain.model.PersonRequest
import io.thernal.otto.features.people.api.domain.model.PersonRequestState
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList

/** What asks first; then what ran without asking, while it works and for a day after, so the owner learns of it. */
internal fun List<PersonRequest>.toWaitingRequests(now: Instant): ImmutableList<WaitingRequest> {
    val dayAgo = (now - 1.days).toEpochMilliseconds()
    val ran = filter { request ->
        request.isAlways && request.state != PersonRequestState.Asks &&
            (request.state == PersonRequestState.Running || request.updatedAt > dayAgo)
    }
    return (asking() + ran)
        .map { request ->
            WaitingRequest(
                id = request.id,
                command = request.command,
                person = request.person,
                state = request.state,
                ago = agoOf(at = request.createdAt, now = now),
            )
        }
        .toImmutableList()
}

/** The requests that wait on the owner. */
internal fun List<PersonRequest>.asking(): List<PersonRequest> {
    return filter { request -> request.state == PersonRequestState.Asks }
}
