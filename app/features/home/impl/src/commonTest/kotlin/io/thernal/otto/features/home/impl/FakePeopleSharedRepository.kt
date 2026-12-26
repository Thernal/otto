package io.thernal.otto.features.home.impl

import io.thernal.otto.features.people.api.domain.model.Person
import io.thernal.otto.features.people.api.domain.model.PersonRequest
import io.thernal.otto.features.people.api.domain.model.PersonRequestState
import io.thernal.otto.features.people.api.domain.repository.PeopleSharedRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf

internal class FakePeopleSharedRepository : PeopleSharedRepository {
    val requests = MutableStateFlow<List<PersonRequest>>(emptyList())

    fun ask(
        id: String,
        state: PersonRequestState,
        at: Long,
        isAlways: Boolean = false,
    ) {
        requests.value += PersonRequest(
            id = id,
            macId = "m1",
            mac = "Work-Mac",
            personId = "person-1",
            person = "Mira",
            command = "build-shopfront",
            words = "Build the app",
            params = emptyMap(),
            state = state,
            isAlways = isAlways,
            path = null,
            sessionId = null,
            error = null,
            createdAt = at,
            updatedAt = at,
        )
    }

    override fun people(): Flow<List<Person>> {
        return flowOf(emptyList())
    }

    override fun requests(): Flow<List<PersonRequest>> {
        return requests
    }
}
