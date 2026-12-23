package io.thernal.otto.features.otto.impl.data.repository

import dev.mokkery.answering.returns
import dev.mokkery.every
import dev.mokkery.mock
import io.thernal.otto.features.otto.api.domain.model.OttoHandedFile
import io.thernal.otto.features.otto.impl.domain.repository.OttoFileRepository
import io.thernal.otto.features.otto.impl.domain.repository.OttoRepository
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest

class OttoSharedRepositoryImplTest {
    @Test
    fun `a file handed over is there until this phone opens it`() = runTest {
        val files = listOf("new", "read").map { id ->
            OttoHandedFile(
                messageId = "m-$id",
                fileId = id,
                name = "$id.md",
                mime = "text/markdown",
                size = 10,
                title = null,
                path = null,
                createdAt = 1,
            )
        }
        val ottoFileRepository = mock<OttoFileRepository> {
            every { handed() } returns flowOf(files)
            every { savedIds() } returns flowOf(setOf("read"))
        }
        val repository = OttoSharedRepositoryImpl(ottoRepository = mock<OttoRepository>(), ottoFileRepository)

        assertEquals(listOf("new"), repository.unopenedFiles().first().map { file -> file.fileId })
    }
}
