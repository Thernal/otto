package io.thernal.otto.features.otto.impl.data.source

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import io.thernal.otto.features.otto.impl.data.model.OttoFileEntity
import io.thernal.otto.features.otto.impl.data.model.OttoMessageEntity
import kotlinx.coroutines.flow.Flow

/** What came from Otto and the agents, and the files saved. The tables of tasks and cards are an older version's. */
@Dao
interface OttoDao {
    /** A message stored before stays as it is: the history and the inbox bring the same ones. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMessages(messages: List<OttoMessageEntity>)

    /** The newest [limit] messages that hand the owner a file, the newest first. */
    @Query("SELECT * FROM otto_message WHERE fileId IS NOT NULL ORDER BY createdAt DESC, id DESC LIMIT :limit")
    fun observeHanded(limit: Int): Flow<List<OttoMessageEntity>>

    @Query("SELECT * FROM otto_message WHERE id = :id")
    suspend fun message(id: String): OttoMessageEntity?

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

    @Query("SELECT * FROM otto_file WHERE fileId = :fileId")
    suspend fun file(fileId: String): OttoFileEntity?

    @Query("SELECT * FROM otto_file")
    fun observeFiles(): Flow<List<OttoFileEntity>>

    @Upsert
    suspend fun upsertFile(file: OttoFileEntity)
}
