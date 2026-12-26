package io.thernal.otto.features.people.api.domain.model

/**
 * Another person whose agent may ask the computer [macId] for work, by the id it was given. Not in yet, [number] is
 * what the owner compares with their screen; [always] are the commands that run without asking.
 */
data class Person(
    val id: String,
    val macId: String,
    val name: String,
    val isIn: Boolean,
    val number: String?,
    val always: List<PersonCommand>,
)
