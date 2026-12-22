package io.thernal.otto.features.otto.impl.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * How far the owner has read the task [taskId]: the `createdAt` of its newest message then. Message ids are not
 * compared — the phone's own and Otto's archive ids are not in one order.
 */
@Entity(tableName = "otto_task_read")
data class OttoTaskReadEntity(
    @PrimaryKey val taskId: String,
    val readAt: Long,
)
