package io.thernal.otto.features.otto.impl.presentation.view.viewer

import dev.mokkery.answering.returns
import dev.mokkery.everySuspend
import dev.mokkery.mock
import io.thernal.otto.core.testing.storeTest
import io.thernal.otto.features.otto.impl.domain.model.OttoSavedFile
import io.thernal.otto.features.otto.impl.domain.repository.OttoFileRepository
import io.thernal.otto.features.otto.impl.presentation.view.viewer.contract.OttoViewerState
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OttoViewerLogicTest {
    private val ottoFileRepository = mock<OttoFileRepository>()

    @Test
    fun `the saved file is read as text`() = runTest {
        everySuspend { ottoFileRepository.saved("f1") } returns
            OttoSavedFile(path = "/otto-files/f1/plan.md", text = "# Plan", isCut = true)

        storeTest(OttoViewerState(), OttoViewerLogic(fileId = "f1", ottoFileRepository = ottoFileRepository)) {
            skipAll()

            assertEquals(expected = "# Plan", actual = state.text)
            assertEquals(expected = "/otto-files/f1/plan.md", actual = state.path)
            assertTrue(state.isLoaded && state.isCut)
        }
    }

    @Test
    fun `a file this phone has no copy of has no path`() = runTest {
        everySuspend { ottoFileRepository.saved("f1") } returns null

        storeTest(OttoViewerState(), OttoViewerLogic(fileId = "f1", ottoFileRepository = ottoFileRepository)) {
            skipAll()

            assertTrue(state.isLoaded)
            assertNull(state.path)
        }
    }
}
