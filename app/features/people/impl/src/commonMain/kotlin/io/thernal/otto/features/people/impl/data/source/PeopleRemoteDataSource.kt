package io.thernal.otto.features.people.impl.data.source

import io.thernal.otto.core.protocol.PersonDto
import io.thernal.otto.core.protocol.RequestDto
import kotlinx.coroutines.flow.Flow

/** `/people` and `/requests`, which the daemons write and the owner reads. */
interface PeopleRemoteDataSource {
    fun people(): Flow<Map<String, PersonDto>>

    fun requests(): Flow<Map<String, RequestDto>>
}
