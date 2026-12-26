package io.thernal.otto.features.people.impl.domain.repository

import io.thernal.otto.features.people.api.domain.model.Person
import io.thernal.otto.features.people.api.domain.model.PersonRequest
import io.thernal.otto.features.people.api.domain.repository.PeopleSharedRepository
import io.thernal.otto.features.people.impl.domain.model.Invite
import io.thernal.otto.features.people.impl.domain.model.Joining
import io.thernal.otto.features.people.impl.domain.model.RequestAnswer
import io.thernal.otto.features.people.impl.domain.model.RequestProject

/** Each call is a signed command to the computer it is about; it throws a `Failure` when it was not done. */
interface PeopleRepository : PeopleSharedRepository {
    suspend fun invite(macId: String): Invite

    /** Lets [person] in, whose number the owner compared. */
    suspend fun add(person: Person)

    suspend fun remove(person: Person)

    /** [command] asks the owner again. */
    suspend fun stop(
        person: Person,
        command: String,
    )

    /** Answers [request] as it is shown; [path] is the folder allowed work goes to. */
    suspend fun answer(
        request: PersonRequest,
        answer: RequestAnswer,
        path: String?,
    )

    /** The projects of the computer [macId]. */
    suspend fun projects(macId: String): List<RequestProject>

    /** Has the owner's computer [macId] take another person's invitation, as [name]. */
    suspend fun join(
        macId: String,
        link: String,
        name: String,
    ): Joining
}
