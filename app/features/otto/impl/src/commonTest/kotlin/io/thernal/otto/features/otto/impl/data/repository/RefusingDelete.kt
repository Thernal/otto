package io.thernal.otto.features.otto.impl.data.repository

import io.thernal.otto.core.firebase.database.api.data.DatabaseException
import io.thernal.otto.core.firebase.database.api.data.RealtimeDatabase
import kotlinx.serialization.json.JsonElement

/** [database] whose writes fail: the rules refuse a phone's delete. */
class RefusingDelete(
    private val database: RealtimeDatabase,
) : RealtimeDatabase by database {
    override suspend fun update(
        path: String,
        values: Map<String, JsonElement>,
    ) {
        throw DatabaseException(message = "Permission denied", isPermissionDenied = true)
    }
}
