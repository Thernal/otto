package io.thernal.otto.features.otto.impl.data.repository

import io.thernal.otto.features.otto.api.domain.model.OttoHandedFile
import io.thernal.otto.features.otto.api.domain.model.OttoSharedFile
import io.thernal.otto.features.otto.api.domain.model.OttoSharedLocal
import io.thernal.otto.features.otto.api.domain.model.OttoSharedPhoto
import io.thernal.otto.features.otto.api.domain.repository.OttoSharedRepository
import io.thernal.otto.features.otto.impl.domain.model.OttoPhoto
import io.thernal.otto.features.otto.impl.domain.model.OttoUpload
import io.thernal.otto.features.otto.impl.domain.repository.OttoFileRepository
import io.thernal.otto.features.otto.impl.domain.repository.OttoRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

/** What the rest of the app may know of Otto, and what it uploads for it. */
class OttoSharedRepositoryImpl(
    private val ottoRepository: OttoRepository,
    private val ottoFileRepository: OttoFileRepository,
) : OttoSharedRepository {
    override fun assistantMacIds(): Flow<Set<String>> {
        return ottoRepository.assistantMacIds().distinctUntilChanged()
    }

    override fun localOttos(): Flow<Map<String, OttoSharedLocal>> {
        return ottoRepository.localOttos().distinctUntilChanged()
    }

    override fun unopenedFiles(): Flow<List<OttoHandedFile>> {
        return combine(ottoFileRepository.handed(), ottoFileRepository.savedIds()) { files, saved ->
            files.filterNot { file -> file.fileId in saved }
        }
            .distinctUntilChanged()
    }

    override fun newUploadId(): String {
        return ottoRepository.newFileId()
    }

    override fun uploadFile(
        macId: String,
        id: String,
        file: OttoSharedFile,
    ): Flow<Float> {
        val upload = OttoUpload(id = id, uri = file.uri, name = file.name, mime = file.mime, size = file.size ?: 0)
        return ottoRepository.uploadFileTo(macId = macId, file = upload)
    }

    override suspend fun uploadPhoto(
        macId: String,
        photo: OttoSharedPhoto,
    ): String {
        val shared = OttoPhoto(name = photo.name, mime = photo.mime, bytes = photo.bytes)
        return ottoRepository.uploadPhotoTo(macId = macId, photo = shared)
    }

    override suspend fun discardUpload(
        macId: String,
        id: String,
    ) {
        ottoRepository.discardUpload(macId = macId, id = id)
    }
}
