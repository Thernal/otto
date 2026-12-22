package io.thernal.otto.features.otto.impl.domain.repository

import io.thernal.otto.features.otto.impl.domain.model.OttoFileOpening
import io.thernal.otto.features.otto.impl.domain.model.OttoSavedFile
import kotlinx.coroutines.flow.Flow

/** The files Otto hands the owner: taken from the database to this phone once, then opened from the phone's copy. */
interface OttoFileRepository {
    /** The ids of the files this phone has saved. */
    fun savedIds(): Flow<Set<String>>

    /**
     * Opens the file [fileId]: its copy on this phone, or — when there is none — read from the database, checked, saved and
     * deleted there. Ends with [OttoFileOpening.Saved], [OttoFileOpening.Gone] or [OttoFileOpening.Corrupt]; throws
     * when the database cannot be read.
     */
    fun open(fileId: String): Flow<OttoFileOpening>

    /** The saved copy of [fileId], its start read as text; `null` when there is none. */
    suspend fun saved(fileId: String): OttoSavedFile?
}
