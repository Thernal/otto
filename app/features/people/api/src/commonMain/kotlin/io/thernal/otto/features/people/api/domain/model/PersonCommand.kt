package io.thernal.otto.features.people.api.domain.model

/** A command a person may always have run, in the folder [path] of their computer. */
data class PersonCommand(
    val name: String,
    val path: String,
)
