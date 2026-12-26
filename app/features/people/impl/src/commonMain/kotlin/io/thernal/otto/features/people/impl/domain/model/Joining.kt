package io.thernal.otto.features.people.impl.domain.model

/** The [computer] an invitation is from, whose owner compares [number] now. */
data class Joining(
    val computer: String,
    val number: String,
)
