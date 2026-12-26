package io.thernal.otto.features.people.impl.presentation.preview

import io.thernal.otto.features.people.api.domain.model.Person
import io.thernal.otto.features.people.api.domain.model.PersonCommand

internal val PreviewPerson = Person(
    id = "person-1",
    macId = "m1",
    name = "Mira",
    isIn = true,
    number = null,
    always = listOf(
        PersonCommand(name = "build-shopfront", path = "~/Projects/shopfront"),
        PersonCommand(name = "test-shopfront", path = "~/Projects/shopfront"),
    ),
)
