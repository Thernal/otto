package io.thernal.otto.features.otto.api.domain.repository

import io.thernal.otto.features.otto.api.domain.model.OttoHandedFile
import io.thernal.otto.features.otto.api.domain.model.OttoSharedFile
import io.thernal.otto.features.otto.api.domain.model.OttoSharedLocal
import io.thernal.otto.features.otto.api.domain.model.OttoSharedPhoto
import kotlinx.coroutines.flow.Flow

/** What Otto tells the rest of the app. */
interface OttoSharedRepository {
    /** The computers that run an Otto the chat is with, once known — a local Otto is not one of them. */
    fun assistantMacIds(): Flow<Set<String>>

    /** The computers that run a local Otto, each with its state: shown among the computers, never chatted with. */
    fun localOttos(): Flow<Map<String, OttoSharedLocal>>

    /** The files agents handed the owner that this phone has not opened, the newest first. */
    fun unopenedFiles(): Flow<List<OttoHandedFile>>

    /** A key for a file about to be uploaded: the name of its `/uploads` node. */
    fun newUploadId(): String

    /**
     * [file] to computer [macId]'s `/uploads/{id}`, in chunks, as Otto's chat sends its files: the fraction done, 0 to
     * 1, completing once the server holds it. Fails when the file is empty, unreadable or over 20 MB, or the upload
     * does; a failed one is taken back.
     */
    fun uploadFile(
        macId: String,
        id: String,
        file: OttoSharedFile,
    ): Flow<Float>

    /** [photo] to computer [macId]'s `/uploads`; its id. Throws when the server does not take it in time. */
    suspend fun uploadPhoto(
        macId: String,
        photo: OttoSharedPhoto,
    ): String

    /** Takes upload [id] back out of computer [macId]'s `/uploads`, best effort: one the owner removed. */
    suspend fun discardUpload(
        macId: String,
        id: String,
    )
}
