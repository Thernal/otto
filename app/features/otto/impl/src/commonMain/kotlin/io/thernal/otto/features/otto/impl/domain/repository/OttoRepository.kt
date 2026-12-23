package io.thernal.otto.features.otto.impl.domain.repository

import io.thernal.otto.features.otto.api.domain.model.OttoSharedLocal
import io.thernal.otto.features.otto.impl.domain.model.OttoAssistant
import io.thernal.otto.features.otto.impl.domain.model.OttoUpload
import io.thernal.otto.features.otto.impl.domain.model.OttoManager
import io.thernal.otto.features.otto.impl.domain.model.OttoPhoto
import kotlinx.coroutines.flow.Flow

/**
 * Otto on the owner's computers: where it runs and what it does, the one the page is with, and what the phone puts on a
 * computer for it or for an agent. What Otto and the agents post comes from the inbox and, once, from the history on
 * Otto's computer: the phone keeps it for the files it hands over.
 */
interface OttoRepository {
    fun assistant(): Flow<OttoAssistant?>

    /** The computers that run an Otto the page may be with: a local Otto is not one. */
    fun assistantMacIds(): Flow<Set<String>>

    /** The computers that run a local Otto, its computer's alone, each with its state. */
    fun localOttos(): Flow<Map<String, OttoSharedLocal>>

    /** Every computer's Otto, the one the page is with marked, each with how many of its chats wait on the owner. */
    fun managers(): Flow<List<OttoManager>>

    /** The page is with [macId]'s Otto from now on. */
    suspend fun chooseManager(macId: String)

    /** A key for a file about to be uploaded: the name of its Storage object and of its `/uploads` node. */
    fun newFileId(): String

    /**
     * Streams [file] from the phone to computer [macId]'s `/uploads`: the fraction done, 0 to 1, completing once it is
     * there. Fails when the upload does; collecting it again starts it over.
     */
    fun uploadFileTo(
        macId: String,
        file: OttoUpload,
    ): Flow<Float>

    /** [photo] to computer [macId]'s `/uploads`; its id. Throws when the server does not take it in time. */
    suspend fun uploadPhotoTo(
        macId: String,
        photo: OttoPhoto,
    ): String

    /** Takes upload [id] back out of computer [macId]'s `/uploads`, best effort. */
    suspend fun discardUpload(
        macId: String,
        id: String,
    )

    /** Throws when not sent. */
    suspend fun interrupt()

    /** Throws when not sent. */
    suspend fun renew()

    /** Moves Otto's messages from the inbox, for the app's run; fetches the history once. */
    suspend fun sync()
}
