package io.thernal.otto.features.home.impl

import io.thernal.otto.features.otto.api.domain.model.OttoHandedFile
import io.thernal.otto.features.otto.api.domain.model.OttoSharedFile
import io.thernal.otto.features.otto.api.domain.model.OttoSharedLocal
import io.thernal.otto.features.otto.api.domain.model.OttoSharedPhoto
import io.thernal.otto.features.otto.api.domain.repository.OttoSharedRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf

/** The files handed over, as a test puts them; the home asks nothing else of it. */
internal class FakeOttoSharedRepository : OttoSharedRepository {
    val files = MutableStateFlow<List<OttoHandedFile>>(emptyList())

    fun hand(
        id: String,
        at: Long,
    ) {
        files.value += OttoHandedFile(
            messageId = id,
            fileId = id,
            name = "$id.md",
            mime = "text/markdown",
            size = 1,
            title = null,
            path = null,
            createdAt = at,
        )
    }

    override fun unopenedFiles(): Flow<List<OttoHandedFile>> = files

    override fun assistantMacIds(): Flow<Set<String>> = flowOf(emptySet())

    override fun localOttos(): Flow<Map<String, OttoSharedLocal>> = flowOf(emptyMap())

    override fun newUploadId(): String = error("not asked for by the home")

    override fun uploadFile(
        macId: String,
        id: String,
        file: OttoSharedFile,
    ): Flow<Float> = error("not asked for by the home")

    override suspend fun uploadPhoto(
        macId: String,
        photo: OttoSharedPhoto,
    ): String = error("not asked for by the home")

    override suspend fun discardUpload(
        macId: String,
        id: String,
    ) = error("not asked for by the home")
}
