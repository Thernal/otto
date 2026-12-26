package io.thernal.otto.features.people.impl.data.mapper

import io.thernal.otto.core.protocol.PersonDto
import io.thernal.otto.core.protocol.PersonState
import io.thernal.otto.features.people.api.domain.model.Person
import io.thernal.otto.features.people.api.domain.model.PersonCommand
import kotlinx.coroutines.flow.map

internal fun PersonDto.toPerson(id: String): Person {
    return Person(
        id = id,
        macId = macId,
        name = name,
        isIn = state == PersonState.In,
        number = number,
        always = always.map { (command, allowed) -> PersonCommand(name = command, path = allowed.path) }
            .sortedBy(PersonCommand::name),
    )
}
