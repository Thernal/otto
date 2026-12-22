package io.thernal.otto.features.otto.impl.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import io.thernal.otto.core.protocol.ActionState

/**
 * A card as `/actions` last showed it, kept for good: the Mac sweeps the node a day after the card's time. [run],
 * [inputs] and [result] are that node's fields, as JSON; [kid] and [signature] the Mac's, checked each time it shows.
 */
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
    val state: ActionState,
    val result: String?,
    val createdAt: Long,
    val expiresAt: Long,
    val updatedAt: Long,
    val kid: String?,
    val signature: String?,
)
