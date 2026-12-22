package io.thernal.otto.features.otto.impl.data.model

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import io.thernal.otto.core.protocol.TaskState

/**
 * A task as `/tasks` last showed it; [workers] is that node's `workers`, as JSON. [hue] is the phone's own: the task's
 * place in the palette that tells tasks apart, given once ([placeHues]) and kept; -1 until then. [profile] is the wire's
 * `personal` or `work`.
 */
@Entity(tableName = "otto_task")
data class OttoTaskEntity(
    @PrimaryKey val id: String,
    val title: String,
    val project: String?,
    val state: TaskState,
    val summary: String?,
    val waitingOn: String?,
    val workers: String,
    val workbench: String?,
    @ColumnInfo(defaultValue = "'personal'") val profile: String = "personal",
    val createdAt: Long,
    val updatedAt: Long,
    @ColumnInfo(defaultValue = "-1") val hue: Int = NO_HUE,
)

const val NO_HUE = -1
