package io.thernal.otto.features.people.impl.presentation.preview

import io.thernal.otto.features.people.api.domain.model.PersonRequest
import io.thernal.otto.features.people.api.domain.model.PersonRequestState

internal val PreviewRequest = PersonRequest(
    id = "r1",
    macId = "m1",
    mac = "Work-Mac",
    personId = "person-1",
    person = "Mira",
    command = "build-shopfront",
    words = "Build the app and send me the APK.",
    params = mapOf("project" to "Shopfront", "branch" to "main", "kind" to "debug"),
    state = PersonRequestState.Asks,
    isAlways = false,
    path = null,
    sessionId = null,
    error = null,
    createdAt = 0,
    updatedAt = 0,
)
