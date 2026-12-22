package io.thernal.otto.features.otto.impl.data.source

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import io.thernal.otto.features.otto.impl.data.model.OttoActionEntity
import io.thernal.otto.features.otto.impl.data.model.OttoFileEntity
import io.thernal.otto.features.otto.impl.data.model.OttoMessageEntity
import io.thernal.otto.features.otto.impl.data.model.OttoTaskEntity
import io.thernal.otto.features.otto.impl.data.model.OttoTaskReadEntity
import io.thernal.otto.features.otto.impl.data.model.OttoUnreadEntity
import io.thernal.otto.features.otto.impl.domain.model.OttoDelivery
import kotlinx.coroutines.flow.Flow

@Dao
@Suppress("TooManyFunctions") // The chat's messages, the tasks, how far each was read and the action cards.
interface OttoDao {
    /** A message stored before stays as it is: the history and the inbox bring the same ones. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMessages(messages: List<OttoMessageEntity>)

    /**
     * The main chat's: a message with no task is in the chat of its [profile] only (none stored: personal), and every
     * message is in the chat of its manager, [macId], only — one stored with none in every manager's; a null [macId]
     * (no manager known yet) shows them all.
     */
    @Query(
        "SELECT * FROM (SELECT * FROM otto_message WHERE (taskId IS NOT NULL OR COALESCE(profile, 'personal') = " +
            ":profile) AND (:macId IS NULL OR macId IS NULL OR macId = :macId) " +
            "ORDER BY createdAt DESC, id DESC LIMIT :limit) ORDER BY createdAt ASC, id ASC",
    )
    fun observeLatest(
        limit: Int,
        profile: String,
        macId: String?,
    ): Flow<List<OttoMessageEntity>>

    @Query(
        "SELECT * FROM (SELECT * FROM otto_message WHERE taskId = :taskId ORDER BY createdAt DESC, id DESC " +
            "LIMIT :limit) ORDER BY createdAt ASC, id ASC",
    )
    fun observeLatestOfTask(
        taskId: String,
        limit: Int,
    ): Flow<List<OttoMessageEntity>>

    @Query("SELECT * FROM otto_message WHERE id = :id")
    suspend fun message(id: String): OttoMessageEntity?

    @Query("UPDATE otto_message SET delivery = :delivery WHERE id = :id")
    suspend fun setDelivery(
        id: String,
        delivery: OttoDelivery,
    )

    @Query("DELETE FROM otto_message WHERE id = :id")
    suspend fun deleteMessage(id: String)

    @Query(
        "SELECT * FROM otto_message WHERE text LIKE '%' || :pattern || '%' ESCAPE '\\' " +
            "ORDER BY createdAt DESC, id DESC LIMIT :limit",
    )
    fun search(
        pattern: String,
        limit: Int,
    ): Flow<List<OttoMessageEntity>>

    @Query(
        "SELECT COUNT(*) FROM otto_message WHERE createdAt >= :createdAt AND " +
            "(taskId IS NOT NULL OR COALESCE(profile, 'personal') = :profile) AND " +
            "(:macId IS NULL OR macId IS NULL OR macId = :macId)",
    )
    suspend fun countSince(
        createdAt: Long,
        profile: String,
        macId: String?,
    ): Int

    @Query("SELECT COUNT(*) FROM otto_message WHERE taskId = :taskId AND createdAt >= :createdAt")
    suspend fun countSinceOfTask(
        taskId: String,
        createdAt: Long,
    ): Int

    @Query("SELECT * FROM otto_task WHERE id = :id")
    suspend fun task(id: String): OttoTaskEntity?

    @Query("SELECT * FROM otto_task")
    suspend fun allTasks(): List<OttoTaskEntity>

    @Upsert
    suspend fun upsertTasks(tasks: List<OttoTaskEntity>)

    @Query("SELECT * FROM otto_task ORDER BY updatedAt DESC")
    fun observeTasks(): Flow<List<OttoTaskEntity>>

    /** A task's newest message; two that share the millisecond both come, and the caller picks one. */
    @Query(
        "SELECT * FROM otto_message AS message WHERE taskId IS NOT NULL AND createdAt = " +
            "(SELECT MAX(createdAt) FROM otto_message WHERE taskId = message.taskId)",
    )
    fun observeNewestOfTasks(): Flow<List<OttoMessageEntity>>

    /** The main chat's newest message of each profile (`personal` for none stored); two in one millisecond both come. */
    @Query(
        "SELECT * FROM otto_message AS message WHERE taskId IS NULL AND createdAt = " +
            "(SELECT MAX(createdAt) FROM otto_message WHERE taskId IS NULL AND " +
            "COALESCE(profile, 'personal') = COALESCE(message.profile, 'personal'))",
    )
    fun observeNewestOfProfiles(): Flow<List<OttoMessageEntity>>

    /**
     * The main chat's newest message of each profile and manager — the manager its `macId`, none stored one group of
     * its own; two in one millisecond both come.
     */
    @Query(
        "SELECT * FROM otto_message AS message WHERE taskId IS NULL AND createdAt = " +
            "(SELECT MAX(createdAt) FROM otto_message WHERE taskId IS NULL AND " +
            "COALESCE(profile, 'personal') = COALESCE(message.profile, 'personal') AND " +
            "COALESCE(macId, '') = COALESCE(message.macId, ''))",
    )
    fun observeNewestOfManagers(): Flow<List<OttoMessageEntity>>

    /**
     * Per task, Otto's and the daemon's messages newer than what was read — and than [since], for a task never read.
     * A task with none is not in the result.
     */
    @Query(
        "SELECT message.taskId AS taskId, COUNT(*) AS unread FROM otto_message AS message " +
            "LEFT JOIN otto_task_read AS seen ON seen.taskId = message.taskId " +
            "WHERE message.taskId IS NOT NULL AND message.role IN ('Assistant', 'Event') " +
            "AND message.createdAt > MAX(COALESCE(seen.readAt, 0), :since) GROUP BY message.taskId",
    )
    fun observeUnread(since: Long): Flow<List<OttoUnreadEntity>>

    @Query("SELECT readAt FROM otto_task_read WHERE taskId = :taskId")
    suspend fun readAt(taskId: String): Long?

    @Upsert
    suspend fun upsertRead(read: OttoTaskReadEntity)

    @Upsert
    suspend fun upsertActions(actions: List<OttoActionEntity>)

    @Query("SELECT * FROM otto_action ORDER BY createdAt ASC, id ASC")
    fun observeActions(): Flow<List<OttoActionEntity>>

    @Query("SELECT * FROM otto_file WHERE fileId = :fileId")
    suspend fun file(fileId: String): OttoFileEntity?

    @Query("SELECT * FROM otto_file")
    fun observeFiles(): Flow<List<OttoFileEntity>>

    @Upsert
    suspend fun upsertFile(file: OttoFileEntity)
}
