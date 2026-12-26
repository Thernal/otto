package io.thernal.otto.features.people.impl

import io.thernal.otto.core.domain.failure.Failure
import io.thernal.otto.features.people.api.domain.model.Person
import io.thernal.otto.features.people.api.domain.model.PersonRequest
import io.thernal.otto.features.people.impl.domain.model.Invite
import io.thernal.otto.features.people.impl.domain.model.Joining
import io.thernal.otto.features.people.impl.domain.model.RequestAnswer
import io.thernal.otto.features.people.impl.domain.model.RequestProject
import io.thernal.otto.features.people.impl.domain.repository.PeopleRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/** People and requests a test sets, and what it was asked to do, in words. */
internal class FakePeopleRepository : PeopleRepository {
    val people = MutableStateFlow<List<Person>>(emptyList())
    val requests = MutableStateFlow<List<PersonRequest>>(emptyList())
    val sent = mutableListOf<String>()
    var projects = listOf(
        RequestProject(name = "Atlas", path = "~/atlas"),
        RequestProject(name = "Shopfront", path = "~/shop"),
    )
    var isDown = false

    override fun people(): Flow<List<Person>> {
        return people
    }

    override fun requests(): Flow<List<PersonRequest>> {
        return requests
    }

    override suspend fun invite(macId: String): Invite {
        act("invite $macId")
        return Invite(personId = "person-1", url = "otto://join?code=c0de", qr = listOf("10", "01"))
    }

    override suspend fun add(person: Person) {
        act("add ${person.id} ${person.number.orEmpty()}")
    }

    override suspend fun remove(person: Person) {
        act("remove ${person.id}")
    }

    override suspend fun stop(
        person: Person,
        command: String,
    ) {
        act("stop ${person.id} $command")
    }

    override suspend fun answer(
        request: PersonRequest,
        answer: RequestAnswer,
        path: String?,
    ) {
        act("$answer ${request.id} ${path ?: "nowhere"}")
    }

    override suspend fun projects(macId: String): List<RequestProject> {
        return projects
    }

    override suspend fun join(
        macId: String,
        link: String,
        name: String,
    ): Joining {
        act("join $macId $link $name")
        return Joining(computer = "Home-Mac", number = "472916")
    }

    private fun act(what: String) {
        if (isDown) {
            throw Failure(message = "down")
        }
        sent += what
    }
}
