package io.thernal.otto.features.home.impl.domain.repository

import kotlinx.coroutines.flow.Flow

/** What the home keeps on this phone. */
interface HomeRepository {
    /** Whether the home was opened before: the first run opens on Otto. */
    suspend fun isOpenedBefore(): Boolean

    suspend fun setOpened()

    /** The folders and parent agents folded away, by their key. */
    fun folded(): Flow<Set<String>>

    suspend fun toggleFold(key: String)

    /** Folds every one of [keys] away, or opens every one ([isFolded] false); the others keep theirs. */
    suspend fun setFolded(
        keys: Set<String>,
        isFolded: Boolean,
    )

    /** The names this phone gave folders, by the folder's key. */
    fun folderNames(): Flow<Map<String, String>>

    /** Names the folder [key]; a `null` name gives it back the computer's. */
    suspend fun setFolderName(
        key: String,
        name: String?,
    )

    /** When the latest background news the owner opened happened. */
    fun seenEventAt(): Flow<Long>

    suspend fun setSeenEventAt(at: Long)
}
