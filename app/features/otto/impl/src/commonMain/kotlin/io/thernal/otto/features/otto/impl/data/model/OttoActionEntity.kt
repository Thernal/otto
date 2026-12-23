package io.thernal.otto.features.otto.impl.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** The action cards of an older Otto: nothing writes or reads them now, and the table stays so the database is as it was. */
@Entity(tableName = "otto_action", indices = [Index("taskId")])
data class OttoActionEntity(
    @PrimaryKey val id: String,
    val macId: String,
    val mac: String,
    val taskId: String?,
    val title: String,
    val purpose: String,
    val run: String,
    val inputs: String?,
    val digest: String,
    val state: String,
    val result: String?,
    val createdAt: Long,
    val expiresAt: Long,
    val updatedAt: Long,
    val kid: String?,
    val signature: String?,
)
