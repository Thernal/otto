package io.thernal.otto.features.people.api.domain.repository

import io.thernal.otto.features.people.api.domain.model.Person
import io.thernal.otto.features.people.api.domain.model.PersonRequest
import kotlinx.coroutines.flow.Flow

/** The people the owner let ask their computers for work, and what they asked; now and on every change. */
interface PeopleSharedRepository {
    /** By name; those who ask to join too. */
    fun people(): Flow<List<Person>>

    /** The latest first. */
    fun requests(): Flow<List<PersonRequest>>
}
